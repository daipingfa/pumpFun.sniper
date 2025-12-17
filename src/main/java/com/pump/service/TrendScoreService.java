package com.pump.service;

import com.pump.trade.Position;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 趋势多因子评分服务 v2.1 (改进版)
 *
 * 主要改进：
 *  - EMA 初始化使用 SMA（更稳）
 *  - Volume ROC 的 MA 排除当前点
 *  - Pullback 使用首次 max 的索引来定位局部底
 *  - 返回前把 finalScore 写回 position（注意并发/持久化）
 *  - 常量集中，便于调参
 */
@Slf4j
@Service
public class TrendScoreService {

    // ========== 可调常量 ==========
    private static final int WINDOW_SIZE = 100;
    private static final double ALPHA_EMA_SMOOTH = 0.4; // Pump币需更快的平滑: EMA(4)~0.4
    private static final double INIT_FALLBACK_SCORE = 50.0;

    // 因子权重（和为1）
    private static final double W_ACCEL = 0.30;
    private static final double W_TREND = 0.20;
    private static final double W_VOLUME = 0.20;
    private static final double W_PULLBACK = 0.15;
    private static final double W_VOL = 0.15;

    // Sigmoid 敏感度 (大幅降低以适应 Pump 币 10-50% 的高波动)
    private static final double SENS_ACCEL = 10.0; // 原 50.0
    private static final double SENS_TREND = 6.0;  // 原 40.0
    private static final double SENS_VOLUME = 3.0; // 原 5.0


    // ===============================

    public double calculateScore(Position position) {
        // 防御性复制：CopyOnWriteArrayList 的 subList 在原列表修改时会抛出 CME
        // 所以我们先创建一个局部副本，后续所有操作都基于这个副本
        List<Position.PricePoint> historySnapshot = new ArrayList<>(position.getPriceHistory());

        if (historySnapshot.size() < 25) {
            return INIT_FALLBACK_SCORE;
        }

        int startIndex = Math.max(0, historySnapshot.size() - WINDOW_SIZE);
        List<Position.PricePoint> data = historySnapshot.subList(startIndex, historySnapshot.size());

        // raw factors
        double rawAccel = calcAccelerationRaw(data);
        double rawTrend = calcTrendRaw(data);
        double rawVolume = calcVolumeRaw(data);
        double rawPullback = calcPullbackRaw(data);
        double rawVolatility = calcVolatilityRaw(data);

        // normalization to 0..1
        double normAccel = safeSigmoid(rawAccel * SENS_ACCEL);
        double normTrend = safeSigmoid(rawTrend * SENS_TREND);
        double normVolume = safeSigmoid(rawVolume * SENS_VOLUME);
        double normPullback = clamp(rawPullback, 0.0, 1.0);
        double normVolatility = 1.0 / (1.0 + rawVolatility * 50.0); // same idea as before

        double finalRawScore = (normAccel * W_ACCEL) +
                (normTrend * W_TREND) +
                (normVolume * W_VOLUME) +
                (normPullback * W_PULLBACK) +
                (normVolatility * W_VOL);

        double currentScore = clamp(finalRawScore * 100.0, 0.0, 100.0);

        // EMA smoothing with previous score
        double prevScore = position.getTrendScore();
        if (prevScore <= 0.1) prevScore = INIT_FALLBACK_SCORE;

        double finalScore = (currentScore * ALPHA_EMA_SMOOTH) + (prevScore * (1 - ALPHA_EMA_SMOOTH));
        finalScore = clamp(finalScore, 0.0, 100.0);

        // 把计算后的 score 写回 position（注意：如果 position 被多个线程访问或需要持久化，外层需保证同步或持久化流程）
        try {
            position.setTrendScore(finalScore);
        } catch (Exception e) {
            log.debug("Unable to set trend score to position (maybe immutable) - computed: {}", finalScore);
        }

        return finalScore;
    }

    /**
     * 检测是否存在操纵风险（刷量、死板拉升）
     * 依据：
     * 1. 量能变异系数 (CV) 极低 -> 机器刷量
     * 2. 价格波动率极低但持续上涨 -> 控盘拉升
     */
    public boolean isManipulationSuspected(Position position) {
        List<Position.PricePoint> historySnapshot = new ArrayList<>(position.getPriceHistory());
        if (historySnapshot.size() < 20) return false;

        List<Double> vols = extractVolumes(historySnapshot);
        // 取最近 20 个点
        int start = Math.max(0, vols.size() - 20);
        List<Double> recentVols = vols.subList(start, vols.size());

        double volMean = 0;
        for (double v : recentVols) volMean += v;
        volMean /= recentVols.size();

        if (volMean > 0) {
            double volVar = 0;
            for (double v : recentVols) volVar += Math.pow(v - volMean, 2);
            double volStd = Math.sqrt(volVar / recentVols.size());
            double volCv = volStd / volMean;

            // 正常的市场量能 CV 通常 > 0.3。如果是机器均匀刷单，CV 会非常低。
            // 结合价格涨幅过滤：只有在上涨时，低波动才可疑（死币横盘不属于操纵）
            if (volCv < 0.15) {
                // 检查价格涨幅 (最近20个点)
                List<Double> prices = extractPrices(historySnapshot);
                int pStart = Math.max(0, prices.size() - 20);
                double priceStart = prices.get(pStart);
                double priceEnd = prices.get(prices.size() - 1);

                if (priceStart > 0) {
                    double priceChange = (priceEnd - priceStart) / priceStart;
                    // 如果 CV < 0.15 且 上涨 > 5%，判定为操纵
                    if (priceChange > 0.05) {
                        return true;
                    }
                }
            }
        }

        // 2. 价格“直尺画线”检测 (线性回归 R^2 > 0.95)
        // 仅在显著上涨时检测
        List<Double> prices = extractPrices(historySnapshot);
        int n = prices.size();
        int lookback = Math.min(20, n);
        if (lookback > 5) {
            double[] y = new double[lookback];
            double[] x = new double[lookback];
            for (int i = 0; i < lookback; i++) {
                y[i] = prices.get(n - lookback + i);
                x[i] = i;
            }

            // 检查是否上涨
            if (y[lookback-1] > y[0] * 1.05) { // 涨幅 > 5%
                double r2 = calculateR2(x, y);
                if (r2 > 0.95) return true; // 极度线性的拉升
            }
        }

        return false;
    }

    private double calculateR2(double[] x, double[] y) {
        int n = x.length;
        double sumX = 0, sumY = 0, sumXY = 0, sumX2 = 0, sumY2 = 0;
        for (int i = 0; i < n; i++) {
            sumX += x[i];
            sumY += y[i];
            sumXY += x[i] * y[i];
            sumX2 += x[i] * x[i];
            sumY2 += y[i] * y[i];
        }

        double numerator = n * sumXY - sumX * sumY;
        double denominator = Math.sqrt((n * sumX2 - sumX * sumX) * (n * sumY2 - sumY * sumY));

        if (denominator == 0) return 0.0;
        double r = numerator / denominator;
        return r * r;
    }

    // ========================= Raw factor calculations =========================

    private double calcAccelerationRaw(List<Position.PricePoint> data) {
        List<Double> prices = extractPrices(data);
        double ema7 = calculateSeriesEMA(prices, 7);
        double ema21 = calculateSeriesEMA(prices, 21);
        if (ema21 == 0) return 0.0;
        return (ema7 / ema21) - 1.0;
    }

    private double calcTrendRaw(List<Position.PricePoint> data) {
        List<Double> prices = extractPrices(data);
        double ema5 = calculateSeriesEMA(prices, 5);
        double ema12 = calculateSeriesEMA(prices, 12);
        if (ema12 == 0) return 0.0;
        return (ema5 / ema12) - 1.0;
    }

    /**
     * Volume ROC: (vol_now - ma_prev) / ma_prev
     * ma_prev 使用过去 N 个点 (排除当前点)
     */
    private double calcVolumeRaw(List<Position.PricePoint> data) {
        List<Double> vols = extractVolumes(data);
        if (vols.isEmpty()) return 0.0;
        int size = vols.size();
        double currentVol = vols.get(size - 1);

        int period = Math.min(10, size - 1); // 排除当前点，因此至少要有1个历史点
        if (period <= 0) {
            return 0.0;
        }

        // 修正后的逻辑：取最近 period 个（不含当前）点
        // 例如 size=3, period=2. indices: 0, 1. (current is 2)
        // size-1-period = 3-1-2 = 0. end = size-2 = 1.
        double sum = 0.0;
        for (int i = size - 1 - period; i <= size - 2; i++) {
            sum += vols.get(i);
        }
        double maPrev = sum / period;
        if (maPrev == 0.0) return 0.0;
        return (currentVol - maPrev) / maPrev;
    }

    /**
     * Pullback 健康度：
     * - 在最近 20 根 K 线中找局部高点 (Pump 币特性)
     * - 在该峰值之后找最小值作为局部底
     * - 计算 drawdown 和 rebound
     * 返回 0..1（1 最健康）
     */
    private double calcPullbackRaw(List<Position.PricePoint> data) {
        if (data == null || data.isEmpty()) return 0.5;
        int n = data.size();
        List<Double> prices = extractPrices(data);

        // 仅在最近 20 个点中寻找局部峰值 (Pump 币生命周期短)
        int lookback = Math.min(20, n);
        double max = Double.NEGATIVE_INFINITY;
        int maxIdx = -1;

        for (int i = n - lookback; i < n; i++) {
            double v = prices.get(i);
            if (v > max) {
                max = v;
                maxIdx = i;
            }
        }

        if (maxIdx < 0) return 0.5;
        // 如果 max 出现在最后，说明正在创新高 -> 健康
        if (maxIdx == n - 1) return 1.0;

        // 在 maxIdx 之后找最小值
        double minAfter = Double.POSITIVE_INFINITY;
        for (int i = maxIdx + 1; i < n; i++) {
            double v = prices.get(i);
            if (v < minAfter) minAfter = v;
        }
        double current = prices.get(n - 1);
        if (minAfter == Double.POSITIVE_INFINITY) minAfter = current;

        // 计算 drawdown 和 rebound
        if (max == 0.0) return 0.5;
        double drawdown = (max - minAfter) / max;
        double bounce = 0.0;
        if (max != minAfter) {
            bounce = (current - minAfter) / (max - minAfter);
        } else {
            return 1.0;
        }

        if (drawdown > 0.30) return 0.0; // 放宽到 30% 容忍度
        if (drawdown < 0.05) return 1.0;

        // 中间区间的线性映射
        double base = 0.4;
        double score = base + clamp(bounce, 0.0, 1.0) * (1.0 - base);
        return clamp(score, 0.0, 1.0);
    }

    /**
     * 波动率：简化 ATR 近似 = mean(abs(diff)) / price
     * 增加趋势过滤：如果横盘或阴跌但波动率低，分数应惩罚，而非奖励
     */
    private double calcVolatilityRaw(List<Position.PricePoint> data) {
        if (data == null || data.size() < 5) return 0.0; // 需要至少5个点判断趋势
        List<Double> prices = extractPrices(data);

        // 趋势过滤：如果是下降趋势，波动率再低也不能给高分
        int n = prices.size();
        double current = prices.get(n - 1);
        double prev5 = prices.get(n - 5);
        if (current < prev5) {
            // 下降趋势，直接返回高波动率值(归一化后低分)或者直接惩罚
            // 这里我们通过返回一个较大的 rawVolatility 来降低最终分数
            return 1.0; // raw=1.0 -> norm = 1/(1+50) ~ 0.02
        }

        double sumTr = 0.0;
        int count = 0;
        for (int i = 1; i < n; i++) {
            sumTr += Math.abs(prices.get(i) - prices.get(i - 1));
            count++;
        }
        if (count == 0) return 0.0;
        double atr = sumTr / count;
        if (current == 0.0) return 0.0;
        return atr / current;
    }

    // ========================= Utilities =========================

    private List<Double> extractPrices(List<Position.PricePoint> data) {
        List<Double> out = new ArrayList<>(data.size());
        for (var p : data) out.add(p.getPrice().doubleValue());
        return out;
    }

    private List<Double> extractVolumes(List<Position.PricePoint> data) {
        List<Double> out = new ArrayList<>(data.size());
        for (var p : data) out.add((double) p.getVolume());
        return out;
    }

    /**
     * 更稳的 EMA：如果 series 长度 >= n，使用前 n 个点的 SMA 作为初始值；否则使用全序列 SMA。
     */
    private double calculateSeriesEMA(List<Double> series, int n) {
        if (series == null || series.isEmpty()) return 0.0;
        int len = series.size();
        double alpha = 2.0 / (n + 1.0);

        // 初始值 -- 用前 min(n, len) 个点的 SMA
        int initCount = Math.min(n, len);
        double sumInit = 0.0;
        for (int i = 0; i < initCount; i++) sumInit += series.get(i);
        double ema = sumInit / initCount;

        for (int i = initCount; i < len; i++) {
            ema = series.get(i) * alpha + ema * (1 - alpha);
        }
        return ema;
    }

    private double safeSigmoid(double x) {
        // 防止 overflow
        if (x > 60) return 1.0;
        if (x < -60) return 0.0;
        return 1.0 / (1.0 + Math.exp(-x));
    }

    private double clamp(double v, double lo, double hi) {
        return Math.max(lo, Math.min(hi, v));
    }
}
