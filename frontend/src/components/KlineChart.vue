<template>
  <a-card title="账户资产趋势图">
    <template #extra>
      <a-space>
        <a-badge :status="wsConnected ? 'success' : 'error'" :text="wsConnected ? '已连接' : '未连接'" />
        <a-select v-model:value="timePeriod" style="width: 100px" size="small" @change="changeTimePeriod">
          <a-select-option value="s1">1秒</a-select-option>
          <a-select-option value="m1">1分钟</a-select-option>
          <a-select-option value="m5">5分钟</a-select-option>
          <a-select-option value="m15">15分钟</a-select-option>
          <a-select-option value="m30">30分钟</a-select-option>
          <a-select-option value="h1">1小时</a-select-option>
          <a-select-option value="h4">4小时</a-select-option>
          <a-select-option value="d1">1天</a-select-option>
          <a-select-option value="w1">1周</a-select-option>
          <a-select-option value="mon1">1月</a-select-option>
          <a-select-option value="y1">1年</a-select-option>
        </a-select>
        <a-select v-model:value="chartType" style="width: 100px" size="small" @change="updateChartType">
          <a-select-option value="line">折线图</a-select-option>
          <a-select-option value="area">面积图</a-select-option>
          <a-select-option value="candlestick">K线图</a-select-option>
        </a-select>
      </a-space>
    </template>
    
    <div 
      ref="chartContainer" 
      class="chart-container" 
      :style="{ height: dataPoints.length > 0 ? '400px' : '0px', overflow: 'hidden' }"
    ></div>
    
    <div v-if="dataPoints.length === 0" class="chart-empty">
      <a-empty description="等待资产数据更新..." />
    </div>
    
    <div v-else class="chart-footer">
      <small style="color: #999">
        数据点数: {{ dataPoints.length }} | 
        最后更新: {{ lastUpdate || '暂无' }}
      </small>
    </div>
  </a-card>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, nextTick } from 'vue';
import { createChart, IChartApi, ISeriesApi, ColorType, Time } from 'lightweight-charts';
import SockJS from 'sockjs-client';
import { Client } from '@stomp/stompjs';

const chartContainer = ref<HTMLDivElement | null>(null);
const chartType = ref<'line' | 'area' | 'candlestick'>('area');
const timePeriod = ref<string>('m5'); // 默认5分钟
const wsConnected = ref(false);
const lastUpdate = ref<string>('');
const dataPoints = ref<any[]>([]);

let chart: IChartApi | null = null;
let series: ISeriesApi<any> | null = null;
let stompClient: Client | null = null;

// 数据点接口
interface KlineDataPoint {
  time: number;  // Unix时间戳（秒）
  value: number;
}

interface CandlestickDataPoint {
  time: number;
  open: number;
  high: number;
  low: number;
  close: number;
}

interface AggregatedKlinePoint {
  time: number;
  open: number;
  high: number;
  low: number;
  close: number;
  value: number;
}

// 连接WebSocket
function connectWebSocket() {
  try {
    // 使用相对路径，通过Vite代理
    const socket = new SockJS('/ws/kline');
    stompClient = new Client({
      webSocketFactory: () => socket,
      reconnectDelay: 5000,
      heartbeatIncoming: 4000,
      heartbeatOutgoing: 4000,
      onConnect: () => {
        console.log('WebSocket连接成功');
        wsConnected.value = true;
        
        // 确保图表已初始化后再设置订阅
        const checkAndSetup = () => {
          if (!chart || !series) {
            console.warn('图表未初始化，等待初始化完成...', 'chart:', !!chart, 'series:', !!series);
            setTimeout(checkAndSetup, 200);
            return;
          }
          console.log('图表已准备好，设置订阅');
          setupSubscriptions();
        };
        
        // 立即检查一次，如果未准备好则延迟重试
        setTimeout(checkAndSetup, 200);
      },
      onDisconnect: () => {
        console.log('WebSocket断开连接');
        wsConnected.value = false;
      },
      onStompError: (frame) => {
        console.error('STOMP错误:', frame);
        wsConnected.value = false;
      }
    });
    
    stompClient.activate();
  } catch (e) {
    console.error('WebSocket连接失败:', e);
    wsConnected.value = false;
  }
}

// 设置所有订阅
function setupSubscriptions() {
  if (!stompClient || !stompClient.connected) {
    console.warn('WebSocket未连接，无法设置订阅');
    return;
  }
  
  console.log('设置WebSocket订阅...');
  
  // 订阅当前时间周期的历史数据
  subscribeToPeriod(timePeriod.value);
  
  // 订阅实时数据更新
  stompClient.subscribe('/topic/kline', (message) => {
    try {
      const data: KlineDataPoint = JSON.parse(message.body);
      console.log('收到实时数据点:', data);
      addDataPoint(data);
    } catch (e) {
      console.error('解析K线数据失败:', e);
    }
  });
  
  // 订阅K线图数据
  stompClient.subscribe('/topic/kline/candlestick', (message) => {
    try {
      const data: CandlestickDataPoint = JSON.parse(message.body);
      console.log('收到K线数据点:', data);
      addCandlestickPoint(data);
    } catch (e) {
      console.error('解析K线数据失败:', e);
    }
  });
  
  console.log('✅ WebSocket订阅设置完成');
}

// 订阅特定时间周期的历史数据
function subscribeToPeriod(period: string) {
  if (!stompClient) {
    console.warn('STOMP客户端未初始化');
    return;
  }
  
  if (!stompClient.connected) {
    console.warn('WebSocket未连接，无法订阅历史数据');
    return;
  }
  
  const topic = `/topic/kline/history/${period}`;
  console.log('订阅历史数据:', topic);
  
  try {
    stompClient.subscribe(topic, (message) => {
      try {
        const parsed = JSON.parse(message.body);
        console.log('收到历史数据响应:', parsed);
        
        // 处理不同的数据格式
        let data: AggregatedKlinePoint[];
        if (Array.isArray(parsed)) {
          // 直接是数组
          data = parsed;
        } else if (parsed && parsed.data && Array.isArray(parsed.data)) {
          // 是包装对象 { data: [...] }
          data = parsed.data;
        } else {
          console.error('未知的数据格式:', parsed);
          return;
        }
        
        console.log(`收到 ${period} 周期历史数据:`, data.length, '条');
        loadHistoryData(data);
      } catch (e) {
        console.error('解析历史数据失败:', e, message.body);
      }
    });
    
    // 请求历史数据
    stompClient.publish({
      destination: '/app/kline/history',
      body: JSON.stringify({ period: period })
    });
    console.log('已请求历史数据，周期:', period);
  } catch (e) {
    console.error('订阅历史数据失败:', e);
  }
}

// 加载历史数据到图表
function loadHistoryData(history: AggregatedKlinePoint[]) {
  console.log('loadHistoryData 被调用, chart:', !!chart, 'series:', !!series, 'history length:', history?.length);
  
  if (!chart || !series) {
    console.warn('图表未初始化，等待初始化完成...');
    // 如果图表未初始化，延迟重试
    setTimeout(() => {
      if (chart && series && history && history.length > 0) {
        loadHistoryData(history);
      }
    }, 500);
    return;
  }
  
  if (!history || !Array.isArray(history) || history.length === 0) {
    console.warn('历史数据为空或格式错误:', history);
    return;
  }
  
  dataPoints.value = [];
  
  try {
    if (chartType.value === 'candlestick') {
      const candlestickData = history.map(p => ({
        time: p.time as Time,
        open: p.open || 0,
        high: p.high || 0,
        low: p.low || 0,
        close: p.close || 0
      }));
      console.log('设置K线数据:', candlestickData.length, '条');
      (series as ISeriesApi<'Candlestick'>).setData(candlestickData);
    } else {
      const lineData = history.map(p => ({
        time: p.time as Time,
        value: p.value || p.close || 0
      }));
      console.log('设置折线/面积图数据:', lineData.length, '条');
      (series as ISeriesApi<'Line' | 'Area'>).setData(lineData);
      dataPoints.value = lineData;
    }
    
    chart.timeScale().fitContent();
    lastUpdate.value = new Date().toLocaleString('zh-CN');
    console.log(`✅ 已加载 ${history.length} 条历史数据到图表`);
  } catch (e) {
    console.error('加载历史数据到图表失败:', e);
  }
}

// 切换时间周期
function changeTimePeriod() {
  if (!stompClient || !wsConnected.value) {
    return;
  }
  subscribeToPeriod(timePeriod.value);
}

// 添加数据点（折线图/面积图）
function addDataPoint(point: KlineDataPoint) {
  if (!chart || !series) {
    return;
  }
  
  // 转换为Time类型
  const time = point.time as Time;
  const value = point.value;
  
  // 添加数据点
  if (chartType.value === 'candlestick') {
    // K线图模式不处理
    return;
  }
  
  (series as ISeriesApi<'Line' | 'Area'>).update({
    time: time,
    value: value
  });
  
  // 更新缓存
  dataPoints.value.push({
    time: time,
    value: value
  });
  
  // 保持最近1000个数据点
  if (dataPoints.value.length > 1000) {
    dataPoints.value.shift();
  }
  
  lastUpdate.value = new Date().toLocaleString('zh-CN');
}

// 添加K线数据点
function addCandlestickPoint(point: CandlestickDataPoint) {
  if (!chart || !series || chartType.value !== 'candlestick') {
    return;
  }
  
  const time = point.time as Time;
  
  (series as ISeriesApi<'Candlestick'>).update({
    time: time,
    open: point.open,
    high: point.high,
    low: point.low,
    close: point.close
  });
  
  lastUpdate.value = new Date().toLocaleString('zh-CN');
}

// 更新图表类型
async function updateChartType() {
  if (!chart || !chartContainer.value) {
    return;
  }
  
  // 移除旧系列
  if (series) {
    chart.removeSeries(series);
    series = null;
  }
  
  await nextTick();
  
  // 创建新系列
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
  
  // 如果有缓存数据，恢复显示
  if (dataPoints.value.length > 0 && chartType.value !== 'candlestick') {
    (series as ISeriesApi<'Line' | 'Area'>).setData(
      dataPoints.value.map(p => ({ time: p.time, value: p.value }))
    );
    chart.timeScale().fitContent();
  }
}

// 初始化图表
async function initChart() {
  if (!chartContainer.value) {
    return;
  }
  
  await nextTick();
  
  if (!chartContainer.value) {
    return;
  }
  
  const container = chartContainer.value;
  // 如果容器高度为0，尝试强制使用默认高度初始化，或者等待
  // 这里我们放宽条件，只要 container 存在就尝试创建
  
  // 如果图表已存在，先移除
  if (chart) {
    chart.remove();
    chart = null;
  }
  
  try {
    chart = createChart(container, {
      width: container.clientWidth || 600,
      height: 400, // 强制指定高度，忽略容器当前可能的0高度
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
    
    // 创建初始系列
    if (chartType.value === 'area') {
      series = chart.addAreaSeries({
        lineColor: '#1677ff',
        topColor: 'rgba(22, 119, 255, 0.3)',
        bottomColor: 'rgba(22, 119, 255, 0.05)',
        lineWidth: 2,
      });
    } else if (chartType.value === 'line') {
      series = chart.addLineSeries({
        color: '#1677ff',
        lineWidth: 2,
      });
    } else {
      series = chart.addCandlestickSeries({
        upColor: '#26a69a',
        downColor: '#ef5350',
        borderVisible: false,
        wickUpColor: '#26a69a',
        wickDownColor: '#ef5350',
      });
    }
    
    console.log('✅ 图表和系列初始化完成, chart:', !!chart, 'series:', !!series, 'type:', chartType.value);
    
    // 响应式调整大小
    const resizeObserver = new ResizeObserver(() => {
      if (chart && chartContainer.value) {
        // 仅在可见且有尺寸时调整
        const width = chartContainer.value.clientWidth;
        // 如果当前是通过 style 设为 0 高度，这里可能不需要 resize height，或者 resize 为 400
        if (width > 0) {
          chart.applyOptions({ 
            width: width,
            height: 400 
          });
        }
      }
    });
    resizeObserver.observe(container);
    
    // 组件卸载时清理
    onUnmounted(() => {
      resizeObserver.disconnect();
    });
  } catch (e) {
    console.error('初始化图表失败:', e);
    // 如果失败，延迟重试
    setTimeout(initChart, 500);
  }
}

// 组件挂载
onMounted(async () => {
  await nextTick();
  await initChart();
  connectWebSocket();
});

// 组件卸载
onUnmounted(() => {
  if (stompClient) {
    stompClient.deactivate();
    stompClient = null;
  }
  if (chart) {
    chart.remove();
    chart = null;
  }
});
</script>

<style scoped>
.chart-container {
  width: 100%;
  position: relative;
}

.chart-empty {
  min-height: 200px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.chart-footer {
  margin-top: 8px;
  text-align: right;
  padding-top: 8px;
  border-top: 1px solid #f0f0f0;
}
</style>
