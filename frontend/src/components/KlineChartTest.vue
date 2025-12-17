<template>
  <a-card title="账户资产趋势图（测试 - 假数据）">
    <template #extra>
      <a-space>
        <a-button size="small" @click="generateMockData">刷新数据</a-button>
        <a-select v-model:value="chartType" style="width: 100px" size="small" @change="updateChartType">
          <a-select-option value="line">折线图</a-select-option>
          <a-select-option value="area">面积图</a-select-option>
          <a-select-option value="candlestick">K线图</a-select-option>
        </a-select>
      </a-space>
    </template>
    <div ref="chartContainer" class="chart-container"></div>
    <div class="chart-footer">
      <small style="color: #999">
        数据点数: {{ mockData.length }} | 
        最后更新: {{ new Date().toLocaleString('zh-CN') }}
      </small>
    </div>
  </a-card>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, nextTick } from 'vue';
import { createChart, IChartApi, ISeriesApi, ColorType, Time, CandlestickData, LineData, AreaData } from 'lightweight-charts';

const chartContainer = ref<HTMLDivElement | null>(null);
const chartType = ref<'line' | 'area' | 'candlestick'>('area');
const mockData = ref<any[]>([]);

let chart: IChartApi | null = null;
let series: ISeriesApi<any> | null = null;

// 生成假数据
function generateMockData() {
  const data: any[] = [];
  const now = Math.floor(Date.now() / 1000); // 当前时间戳（秒）
  let baseValue = 100; // 初始资产值（SOL）
  
  // 生成过去48小时的数据，每5分钟一个点
  for (let i = 288; i >= 0; i--) {
    const time = (now - i * 300) as Time; // 每5分钟（300秒）一个点
    
    // 随机波动：±0.5 SOL
    const change = (Math.random() - 0.5) * 1;
    baseValue = Math.max(50, baseValue + change); // 最低50 SOL
    
    // 生成K线数据（OHLC）
    const open = baseValue;
    const high = baseValue + Math.random() * 2;
    const low = baseValue - Math.random() * 2;
    const close = baseValue + (Math.random() - 0.5) * 1.5;
    baseValue = close;
    
    if (chartType.value === 'candlestick') {
      data.push({
        time: time,
        open: Number(open.toFixed(4)),
        high: Number(high.toFixed(4)),
        low: Number(low.toFixed(4)),
        close: Number(close.toFixed(4)),
      });
    } else {
      data.push({
        time: time,
        value: Number(baseValue.toFixed(4)),
      });
    }
  }
  
  mockData.value = data;
  updateChart();
}

// 更新图表类型
function updateChartType() {
  if (chart && series) {
    chart.removeSeries(series);
    series = null;
  }
  generateMockData();
}

// 更新图表
async function updateChart() {
  if (!chartContainer.value || mockData.value.length === 0) {
    return;
  }
  
  await nextTick();
  
  if (!chartContainer.value) {
    return;
  }
  
  // 创建图表
  if (!chart) {
    chart = createChart(chartContainer.value, {
      width: chartContainer.value.clientWidth,
      height: 400,
      layout: {
        background: { type: ColorType.Solid, color: '#ffffff' },
        textColor: '#333',
      },
      grid: {
        vertLines: { color: '#f0f0f0' },
        horzLines: { color: '#f0f0f0' },
      },
      timeScale: {
        timeVisible: true,
        secondsVisible: false,
      },
    });
    
    // 响应式调整大小
    const resizeObserver = new ResizeObserver(entries => {
      if (chart && chartContainer.value) {
        chart.applyOptions({ 
          width: chartContainer.value.clientWidth,
          height: 400 
        });
      }
    });
    resizeObserver.observe(chartContainer.value);
    
    // 组件卸载时清理
    onUnmounted(() => {
      resizeObserver.disconnect();
      if (chart) {
        chart.remove();
        chart = null;
      }
    });
  }
  
  // 创建或更新系列
  if (!series) {
    if (chartType.value === 'candlestick') {
      series = chart.addCandlestickSeries({
        upColor: '#26a69a',
        downColor: '#ef5350',
        borderVisible: false,
        wickUpColor: '#26a69a',
        wickDownColor: '#ef5350',
      });
    } else if (chartType.value === 'area') {
      series = chart.addAreaSeries({
        lineColor: '#1677ff',
        topColor: 'rgba(22, 119, 255, 0.3)',
        bottomColor: 'rgba(22, 119, 255, 0.05)',
        lineWidth: 2,
      });
    } else {
      series = chart.addLineSeries({
        color: '#1677ff',
        lineWidth: 2,
      });
    }
  }
  
  // 设置数据
  if (chartType.value === 'candlestick') {
    (series as ISeriesApi<'Candlestick'>).setData(mockData.value as CandlestickData[]);
  } else {
    (series as ISeriesApi<'Line' | 'Area'>).setData(mockData.value as LineData[] | AreaData[]);
  }
  
  // 自动缩放
  chart.timeScale().fitContent();
}

// 组件挂载后初始化
onMounted(async () => {
  await nextTick();
  generateMockData();
});
</script>

<style scoped>
.chart-container {
  width: 100%;
  height: 400px;
  position: relative;
}

.chart-footer {
  margin-top: 8px;
  text-align: right;
  padding-top: 8px;
  border-top: 1px solid #f0f0f0;
}
</style>

