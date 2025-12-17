package com.pump.websocket;

import com.pump.entity.AccountBalance;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * K线数据聚合服务
 * 将原始快照数据按不同时间周期聚合为K线数据
 */
@Slf4j
@Service
public class KlineAggregationService {
    
    /**
     * 时间周期枚举
     */
    public enum KlinePeriod {
        S1(1, "1秒"),
        M1(60, "1分钟"),
        M5(300, "5分钟"),
        M15(900, "15分钟"),
        M30(1800, "30分钟"),
        H1(3600, "1小时"),
        H4(14400, "4小时"),
        D1(86400, "1天"),
        W1(604800, "1周"),
        MON1(2592000, "1月"),
        Y1(31536000, "1年");
        
        private final int seconds;
        private final String description;
        
        KlinePeriod(int seconds, String description) {
            this.seconds = seconds;
            this.description = description;
        }
        
        public int getSeconds() {
            return seconds;
        }
        
        public String getDescription() {
            return description;
        }
    }
    
    /**
     * K线数据点
     */
    public static class KlineDataPoint {
        public long time;  // Unix时间戳（秒）
        public double open;
        public double high;
        public double low;
        public double close;
        public double value;  // 折线图/面积图使用
    }
    
    /**
     * 聚合K线数据
     */
    public List<KlineDataPoint> aggregate(List<AccountBalance> snapshots, KlinePeriod period) {
        if (snapshots == null || snapshots.isEmpty()) {
            return new ArrayList<>();
        }
        
        // 按时间排序
        List<AccountBalance> sorted = snapshots.stream()
            .sorted(Comparator.comparing(AccountBalance::getSnapshotTime))
            .collect(Collectors.toList());
        
        // 按时间周期分组
        Map<Long, List<AccountBalance>> grouped = sorted.stream()
            .collect(Collectors.groupingBy(snapshot -> {
                long timestamp = snapshot.getSnapshotTime()
                    .atZone(ZoneId.systemDefault())
                    .toEpochSecond();
                // 对齐到周期边界
                return timestamp / period.getSeconds() * period.getSeconds();
            }));
        
        // 为每组生成K线数据
        List<KlineDataPoint> result = new ArrayList<>();
        for (Map.Entry<Long, List<AccountBalance>> entry : grouped.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .collect(Collectors.toList())) {
            
            List<AccountBalance> group = entry.getValue();
            if (group.isEmpty()) {
                continue;
            }
            
            KlineDataPoint point = new KlineDataPoint();
            point.time = entry.getKey();
            
            // 获取第一个和最后一个快照
            AccountBalance first = group.get(0);
            AccountBalance last = group.get(group.size() - 1);
            
            // 计算OHLC
            BigDecimal open = first.getTotalAssets();
            BigDecimal close = last.getTotalAssets();
            
            BigDecimal high = group.stream()
                .map(AccountBalance::getTotalAssets)
                .max(BigDecimal::compareTo)
                .orElse(open);
            
            BigDecimal low = group.stream()
                .map(AccountBalance::getTotalAssets)
                .min(BigDecimal::compareTo)
                .orElse(open);
            
            point.open = open.doubleValue();
            point.high = high.doubleValue();
            point.low = low.doubleValue();
            point.close = close.doubleValue();
            point.value = close.doubleValue();  // 折线图使用收盘价
            
            result.add(point);
        }
        
        return result;
    }
    
    /**
     * 聚合为折线图数据（使用收盘价）
     */
    public List<KlineDataPoint> aggregateForLine(List<AccountBalance> snapshots, KlinePeriod period) {
        List<KlineDataPoint> klineData = aggregate(snapshots, period);
        // 折线图只需要 value 字段，使用 close 值
        return klineData;
    }
}

