<template>
  <a-card title="资产K线图 (TradingView)" :loading="loading">
    <template #extra>
      <a-space>
        <a-checkbox-group v-model:value="visibleSeries" @change="updateVisibleSeries">
          <a-checkbox value="total">总资产</a-checkbox>
          <a-checkbox value="balance">余额</a-checkbox>
          <a-checkbox value="position">持仓市值</a-checkbox>
        </a-checkbox-group>
        <a-select v-model:value="chartType" style="width: 100px" size="small" @change="updateChartType">
          <a-select-option value="area">面积图</a-select-option>
          <a-select-option value="line">折线图</a-select-option>
          <a-select-option value="candlestick">K线图</a-select-option>
        </a-select>
        <a-button size="small" @click="loadKlineData">刷新</a-button>
      </a-space>
    </template>
    <div ref="chartContainer" class="chart-container"></div>
    <div v-if="hoverData" class="chart-info">
      <a-descriptions :column="4" size="small" bordered>
        <a-descriptions-item label="时间">{{ hoverData.time }}</a-descriptions-item>
        <a-descriptions-item label="总资产">
          <strong>{{ hoverData.totalAssets?.toFixed(4) }} SOL</strong>
        </a-descriptions-item>
        <a-descriptions-item label="余额">{{ hoverData.balance?.toFixed(4) }} SOL</a-descriptions-item>
        <a-descriptions-item label="持仓市值">{{ hoverData.positionValue?.toFixed(4) }} SOL</a-descriptions-item>
        <a-descriptions-item label="盈亏" :span="2">
          <span :style="{ color: (hoverData.profitLoss || 0) >= 0 ? '#52c41a' : '#ff4d4f' }">
            {{ (hoverData.profitLoss || 0) >= 0 ? '+' : '' }}{{ hoverData.profitLoss?.toFixed(4) }} SOL
            ({{ (hoverData.profitLossPercent || 0) >= 0 ? '+' : '' }}{{ hoverData.profitLossPercent?.toFixed(2) }}%)
          </span>
        </a-descriptions-item>
      </a-descriptions>
    </div>
    <div v-else class="chart-info-placeholder">
      <small style="color: #999">将鼠标悬停在图表上查看详细信息</small>
    </div>
  </a-card>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, nextTick } from 'vue';
import { 
  createChart, 
  IChartApi, 
  ISeriesApi, 
  ColorType, 
  Time,
  LineStyle,
  LineWidth
} from 'lightweight-charts';
import { getKlineData, type AccountBalance } from '../api';

const chartContainer = ref<HTMLDivElement | null>(null);
const loading = ref(false);
const chartType = ref<'area' | 'line' | 'candlestick'>('area');
const visibleSeries = ref<string[]>(['total', 'balance', 'position']);
const hoverData = ref<any>(null);

let chart: IChartApi | null = null;
let totalSeries: ISeriesApi<'Area' | 'Line'> | null = null;
let balanceSeries: ISeriesApi<'Line'> | null = null;
let positionSeries: ISeriesApi<'Line'> | null = null;
let refreshInterval: any = null;
let dataCache: AccountBalance[] = [];

async function loadKlineData() {
  if (!chartContainer.value) return;
  
  loading.value = true;
  try {
    const data = await getKlineData(500);
    dataCache = data;
    
    // 转换为 TradingView 格式
    const chartData = data.map((item: AccountBalance) => {
      const timestamp = Math.floor(new Date(item.snapshotTime).getTime() / 1000) as Time;
      return {
        time: timestamp,
        totalAssets: item.totalAssets,
        balance: item.balance,
        positionValue: item.positionValue || 0,
        profitLoss: item.profitLoss,
        profitLossPercent: item.profitLossPercent
      };
    }).sort((a, b) => a.time as number - (b.time as number));
    
    if (!chart) {
      // 初始化图表
      chart = createChart(chartContainer.value, {
        layout: {
          background: { type: ColorType.Solid, color: '#ffffff' },
          textColor: '#333',
        },
        width: chartContainer.value.clientWidth,
        height: 500,
        grid: {
          vertLines: {
            color: '#f0f0f0',
            style: LineStyle.Dotted,
          },
          horzLines: {
            color: '#f0f0f0',
            style: LineStyle.Dotted,
          },
        },
        crosshair: {
          mode: 1, // Normal mode
          vertLine: {
            width: 1 as LineWidth,
            color: '#1677ff',
            style: LineStyle.Solid,
          },
          horzLine: {
            width: 1 as LineWidth,
            color: '#1677ff',
            style: LineStyle.Solid,
          },
        },
        rightPriceScale: {
          borderColor: '#cccccc',
          scaleMargins: {
            top: 0.1,
            bottom: 0.1,
          },
        },
        timeScale: {
          borderColor: '#cccccc',
          timeVisible: true,
          secondsVisible: false,
        },
      });
      
      // 创建总资产系列（主要系列）
      if (chartType.value === 'area') {
        totalSeries = chart.addAreaSeries({
          title: '总资产',
          lineColor: '#1677ff',
          topColor: 'rgba(22, 119, 255, 0.3)',
          bottomColor: 'rgba(22, 119, 255, 0.1)',
          lineWidth: 2,
          priceFormat: {
            type: 'price',
            precision: 4,
            minMove: 0.0001,
          },
        });
      } else {
        totalSeries = chart.addLineSeries({
          title: '总资产',
          color: '#1677ff',
          lineWidth: 2,
          priceFormat: {
            type: 'price',
            precision: 4,
            minMove: 0.0001,
          },
        });
      }
      
      // 创建余额系列
      balanceSeries = chart.addLineSeries({
        title: '余额',
        color: '#52c41a',
        lineWidth: 1.5,
        lineStyle: LineStyle.Dashed,
        priceFormat: {
          type: 'price',
          precision: 4,
          minMove: 0.0001,
        },
        priceScaleId: 'right', // 使用右侧价格轴
      });
      
      // 创建持仓市值系列
      positionSeries = chart.addLineSeries({
        title: '持仓市值',
        color: '#ff7875',
        lineWidth: 1.5,
        lineStyle: LineStyle.Dotted,
        priceFormat: {
          type: 'price',
          precision: 4,
          minMove: 0.0001,
        },
        priceScaleId: 'right',
      });
      
      // 订阅十字光标移动事件
      chart.subscribeCrosshairMove((param) => {
        if (param.point === undefined || !param.time) {
          hoverData.value = null;
          return;
        }
        
        // 从缓存数据中查找对应时间点的数据
        const item = chartData.find((d: any) => d.time === param.time);
        if (item) {
          hoverData.value = {
            time: new Date((item.time as number) * 1000).toLocaleString('zh-CN'),
            totalAssets: item.totalAssets,
            balance: item.balance,
            positionValue: item.positionValue,
            profitLoss: item.profitLoss,
            profitLossPercent: item.profitLossPercent
          };
        }
      });
    }
    
    // 更新数据
    updateSeriesData(chartData);
    
    // 自动缩放
    chart.timeScale().fitContent();
    
    // 响应式调整
    const handleResize = () => {
      if (chart && chartContainer.value) {
        chart.applyOptions({ width: chartContainer.value.clientWidth });
      }
    };
    window.addEventListener('resize', handleResize);
    
  } catch (error) {
    console.error('加载K线数据失败:', error);
  } finally {
    loading.value = false;
  }
}

function updateSeriesData(chartData: any[]) {
  if (!chart || !totalSeries) return;
  
  // 更新总资产系列
  if (visibleSeries.value.includes('total')) {
    totalSeries.setData(chartData.map((d: any) => ({
      time: d.time,
      value: d.totalAssets
    })));
  }
  
  // 更新余额系列
  if (balanceSeries && visibleSeries.value.includes('balance')) {
    balanceSeries.setData(chartData.map((d: any) => ({
      time: d.time,
      value: d.balance
    })));
  }
  
  // 更新持仓市值系列
  if (positionSeries && visibleSeries.value.includes('position')) {
    positionSeries.setData(chartData.map((d: any) => ({
      time: d.time,
      value: d.positionValue
    })));
  }
}

function updateChartType() {
  if (!chart || !chartContainer.value) return;
  
  // 移除旧的总资产系列
  if (totalSeries) {
    chart.removeSeries(totalSeries);
    totalSeries = null;
  }
  
  // 创建新的总资产系列
  if (chartType.value === 'area') {
    totalSeries = chart.addAreaSeries({
      title: '总资产',
      lineColor: '#1677ff',
      topColor: 'rgba(22, 119, 255, 0.3)',
      bottomColor: 'rgba(22, 119, 255, 0.1)',
      lineWidth: 2,
      priceFormat: {
        type: 'price',
        precision: 4,
        minMove: 0.0001,
      },
    });
  } else {
    totalSeries = chart.addLineSeries({
      title: '总资产',
      color: '#1677ff',
      lineWidth: 2,
      priceFormat: {
        type: 'price',
        precision: 4,
        minMove: 0.0001,
      },
    });
  }
  
  // 重新加载数据
  const chartData = dataCache.map((item: AccountBalance) => {
    const timestamp = Math.floor(new Date(item.snapshotTime).getTime() / 1000) as Time;
    return {
      time: timestamp,
      totalAssets: item.totalAssets,
      balance: item.balance,
      positionValue: item.positionValue || 0,
      profitLoss: item.profitLoss,
      profitLossPercent: item.profitLossPercent
    };
  }).sort((a, b) => a.time as number - (b.time as number));
  
  updateSeriesData(chartData);
  chart.timeScale().fitContent();
}

function updateVisibleSeries() {
  if (!dataCache.length) return;
  
  const chartData = dataCache.map((item: AccountBalance) => {
    const timestamp = Math.floor(new Date(item.snapshotTime).getTime() / 1000) as Time;
    return {
      time: timestamp,
      totalAssets: item.totalAssets,
      balance: item.balance,
      positionValue: item.positionValue || 0,
      profitLoss: item.profitLoss,
      profitLossPercent: item.profitLossPercent
    };
  }).sort((a, b) => a.time as number - (b.time as number));
  
  updateSeriesData(chartData);
}

onMounted(async () => {
  await nextTick();
  loadKlineData();
  refreshInterval = setInterval(loadKlineData, 60000); // 每分钟刷新
});

onUnmounted(() => {
  if (chart) {
    chart.remove();
    chart = null;
  }
  totalSeries = null;
  balanceSeries = null;
  positionSeries = null;
  if (refreshInterval) {
    clearInterval(refreshInterval);
  }
});
</script>

<style scoped>
.chart-container {
  min-height: 500px;
  width: 100%;
  position: relative;
}

.chart-info {
  margin-top: 16px;
  padding: 8px;
}

.chart-info-placeholder {
  margin-top: 16px;
  padding: 8px;
  text-align: center;
}
</style>

