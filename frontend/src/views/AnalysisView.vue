<template>
  <div class="analysis-view">
    <a-layout style="height: calc(100vh - 64px)"> <!-- Subtract header height -->
      <a-layout-sider width="300" theme="light" style="border-right: 1px solid #f0f0f0; overflow-y: auto;">
        <div class="sider-header">
          <h3>📜 数据中心</h3>
          <a-button type="primary" size="small" @click="handleStartNewSession">
            <template #icon><PlusOutlined /></template>
            新测试
          </a-button>
        </div>
        <a-menu
          v-model:selectedKeys="selectedSessionKeys"
          mode="inline"
          @select="handleSessionSelect"
        >
          <a-menu-item v-for="session in sessions" :key="session.id">
            <template #icon>
              <ExperimentOutlined v-if="session.isActive" style="color: #52c41a" />
              <HistoryOutlined v-else />
            </template>
            <div class="menu-item-content">
               <span class="session-name">{{ session.name }}</span>
               <div class="session-time">{{ formatDate(session.createTime) }}</div>
            </div>
          </a-menu-item>
        </a-menu>
      </a-layout-sider>
      
      <a-layout-content style="padding: 24px; overflow-y: auto; background: #f5f7fa;">
        <div v-if="loading" class="loading-container">
          <a-spin size="large" tip="加载分析数据..." />
        </div>
        
        <div v-else-if="!currentStats" class="empty-state">
          <a-empty description="请选择一个测试批次查看分析" />
        </div>

        <div v-else>
          <!-- 头部信息 -->
          <div class="header-section">
            <div class="title-row">
              <h2>{{ currentStats.batchName }}</h2>
              <a-space>
                <a-tag color="blue">ID: {{ currentStats.batchId }}</a-tag>
                <a-tag v-if="isActiveSession(currentStats.batchId)" color="green">运行中</a-tag>
              </a-space>
            </div>
            <div class="time-row">
              <ClockCircleOutlined /> 开始时间: {{ formatDate(currentStats.startTime) }}
            </div>
            
            <a-collapse ghost style="margin-top: 10px;">
              <a-collapse-panel key="1" header="🛠️ 查看当时策略配置 (JSON)">
                <pre class="json-config">{{ formatJson(currentStats.strategyConfig) }}</pre>
              </a-collapse-panel>
            </a-collapse>
          </div>

          <!-- 核心指标卡片 -->
          <a-row :gutter="16" class="stats-row">
            <a-col :span="6">
              <a-card hoverable>
                <a-statistic 
                  :title="`总盈亏 (${globalState.currency})`" 
                  :value="currentStats.totalPnL" 
                  :value-style="{ color: currentStats.totalPnL >= 0 ? '#3f8600' : '#cf1322' }"
                >
                  <template #formatter>
                    {{ formatValue(currentStats.totalPnL) }}
                  </template>
                  <template #prefix>
                    <ArrowUpOutlined v-if="currentStats.totalPnL >= 0" />
                    <ArrowDownOutlined v-else />
                  </template>
                </a-statistic>
              </a-card>
            </a-col>
            <a-col :span="6">
              <a-card hoverable>
                <a-statistic 
                  title="胜率" 
                  :value="currentStats.winRate" 
                  :precision="1" 
                  suffix="%" 
                  :value-style="{ color: getWinRateColor(currentStats.winRate) }"
                />
              </a-card>
            </a-col>
            <a-col :span="6">
              <a-card hoverable>
                <a-statistic title="总交易次数" :value="currentStats.totalOrders">
                   <template #suffix>
                     <span style="font-size: 12px; color: #888">
                       (买:{{ currentStats.buyCount }} / 卖:{{ currentStats.sellCount }})
                     </span>
                   </template>
                </a-statistic>
              </a-card>
            </a-col>
             <a-col :span="6">
              <a-card hoverable>
                <a-statistic title="手续费支出" :value="currentStats.totalFee">
                  <template #formatter>
                    {{ formatValue(currentStats.totalFee) }}
                  </template>
                </a-statistic>
              </a-card>
            </a-col>
          </a-row>
          
          <!-- 持仓时间统计 -->
          <a-row :gutter="16" class="stats-row" style="margin-top: 16px;">
            <a-col :span="8">
              <a-card hoverable size="small">
                <a-statistic title="平均持仓时长" :value="currentStats.avgHoldingSeconds || 0">
                   <template #formatter>
                     <ClockCircleOutlined /> {{ formatDuration(currentStats.avgHoldingSeconds) }}
                   </template>
                </a-statistic>
              </a-card>
            </a-col>
            <a-col :span="8">
              <a-card hoverable size="small">
                <a-statistic title="最长持仓" :value="currentStats.maxHoldingSeconds || 0">
                   <template #formatter>
                     {{ formatDuration(currentStats.maxHoldingSeconds) }}
                   </template>
                </a-statistic>
              </a-card>
            </a-col>
            <a-col :span="8">
              <a-card hoverable size="small">
                <a-statistic title="最短持仓" :value="currentStats.minHoldingSeconds === 9223372036854776000 ? 0 : (currentStats.minHoldingSeconds || 0)">
                   <template #formatter>
                     {{ formatDuration(currentStats.minHoldingSeconds) }}
                   </template>
                </a-statistic>
              </a-card>
            </a-col>
          </a-row>

          <a-row :gutter="16" class="stats-row" style="margin-top: 16px;">
            <a-col :span="12">
              <a-card title="最大盈利一单" size="small">
                <span style="color: #3f8600; font-size: 20px; font-weight: bold;">+{{ formatValue(currentStats.maxProfit) }}</span>
              </a-card>
            </a-col>
            <a-col :span="12">
              <a-card title="最大亏损一单" size="small">
                <span style="color: #cf1322; font-size: 20px; font-weight: bold;">{{ formatValue(currentStats.maxLoss) }}</span>
              </a-card>
            </a-col>
          </a-row>
           <!-- 图表区域 -->
          <a-row :gutter="16" style="margin-top: 16px;">
            <a-col :span="16">
              <a-card :title="`💰 资金曲线 (累计盈亏 ${globalState.currency})`" class="chart-card">
                <div ref="pnlChartRef" style="height: 300px;"></div>
              </a-card>
            </a-col>
            <a-col :span="8">
              <a-card title="📊 盈亏分布" class="chart-card">
                 <div ref="pieChartRef" style="height: 300px;"></div>
              </a-card>
            </a-col>
          </a-row>

          <!-- 交易详情表格 -->
          <a-card title="批次交易明细" size="small" style="margin-top: 24px;">
            <a-table 
              :dataSource="currentStats.tradeHistory" 
              :columns="columns" 
              size="small"
              :pagination="{ 
                pageSizeOptions: ['10', '20', '50', '100'],
                showSizeChanger: true,
                showQuickJumper: true,
                defaultPageSize: 10,
                showTotal: (total) => `共 ${total} 条`
              }"
              row-key="timestamp"
            >
              <template #bodyCell="{ column, record }">
                <template v-if="column.key === 'tradeType'">
                  <a-tag :color="record.tradeType === 'BUY' ? 'green' : 'red'">
                    {{ record.tradeType === 'BUY' ? '买入' : '卖出' }}
                  </a-tag>
                </template>
                
                <template v-else-if="column.key === 'tokenMint'">
                  <a-tooltip :title="record.tokenMint">
                    <span class="mint-text">{{ record.tokenMint }}</span>
                  </a-tooltip>
                </template>
                
                <template v-else-if="column.key === 'profit'">
                  <div v-if="record.tradeType === 'SELL'">
                    <span v-if="record.profit !== undefined && record.profit !== null" 
                      :style="{ color: record.profit >= 0 ? '#52c41a' : '#ff4d4f', fontWeight: 'bold' }">
                      {{ record.profit >= 0 ? '+' : '' }}{{ formatValue(record.profit) }}
                    </span>
                    <span v-else style="color: #999; font-style: italic;">N/A</span>
                  </div>
                  <span v-else>--</span>
                </template>
                
                <template v-else-if="column.key === 'timestamp'">
                  {{ new Date(record.timestamp).toLocaleString() }}
                </template>

                <template v-else-if="column.key === 'holdingSeconds'">
                   {{ formatDuration(record.holdingSeconds) }}
                </template>
              </template>
            </a-table>
          </a-card>
        </div>
      </a-layout-content>
    </a-layout>
    
    <!-- 新建会话弹窗 -->
    <a-modal
      v-model:open="isModalVisible"
      title="开始新的测试批次"
      @ok="confirmStartSession"
    >
      <a-form layout="vertical">
        <a-form-item label="批次名称">
          <a-input v-model:value="newSessionName" placeholder="例如：TrendScore V2 参数微调测试" />
        </a-form-item>
        <p style="color: #888">开始新批次将自动保存当前的策略配置，并重置交易统计。</p>
      </a-form>
    </a-modal>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, nextTick, watch, computed } from 'vue';
import { 
  PlusOutlined, ExperimentOutlined, HistoryOutlined, ClockCircleOutlined,
  ArrowUpOutlined, ArrowDownOutlined
} from '@ant-design/icons-vue';
import { message } from 'ant-design-vue';
import { Line, Pie } from '@antv/g2plot';
import { 
  getSessions, startNewSession, getBatchStats, getCurrentBatchId, 
  type TestSession, type BatchAnalysisResult 
} from '../api/analysis';
import { globalState, formatPrice, formatValue } from '../store';

const sessions = ref<TestSession[]>([]);
const selectedSessionKeys = ref<number[]>([]);
const currentStats = ref<BatchAnalysisResult | null>(null);
const loading = ref(false);
const isModalVisible = ref(false);
const newSessionName = ref('');
const activeSessionId = ref<number | null>(null);

const columns = computed(() => [
  {
    title: '时间',
    key: 'timestamp',
    width: 170,
  },
  {
    title: '类型',
    key: 'tradeType',
    width: 80,
  },
  {
    title: '代币',
    key: 'tokenMint',
    width: 350,
  },
  {
    title: `盈亏 (${globalState.currency})`,
    key: 'profit',
    width: 150,
  },
  {
    title: '持仓时长',
    key: 'holdingSeconds',
    width: 120,
  }
]);

// Chart DOM refs
const pnlChartRef = ref<HTMLElement | null>(null);
const pieChartRef = ref<HTMLElement | null>(null);

// Charts instances
let pnlChart: Line | null = null;
let pieChart: Pie | null = null;
let pollingInterval: any = null;

onMounted(async () => {
  await loadSessions();
  // Auto select active session
  activeSessionId.value = await getCurrentBatchId();
  if (activeSessionId.value) {
    // 找到对应的 session id
    const exists = sessions.value.find(s => s.id === activeSessionId.value);
    if (exists) {
        selectedSessionKeys.value = [activeSessionId.value];
        await loadBatchStats(activeSessionId.value);
        startPollingIfActive();
    } else if (sessions.value.length > 0) {
        // Fallback
        selectedSessionKeys.value = [sessions.value[0].id];
        await loadBatchStats(sessions.value[0].id);
    }
  }
});

onUnmounted(() => {
  stopPolling();
  if (pnlChart) pnlChart.destroy();
  if (pieChart) pieChart.destroy();
});

async function loadSessions() {
  try {
    sessions.value = await getSessions();
  } catch (e) {
    message.error('加载批次列表失败');
  }
}

async function handleStartNewSession() {
  newSessionName.value = '';
  isModalVisible.value = true;
}

async function confirmStartSession() {
  try {
    const session = await startNewSession(newSessionName.value || undefined);
    message.success('新测试批次已开始');
    isModalVisible.value = false;
    await loadSessions();
    // Select new session
    selectedSessionKeys.value = [session.id];
    activeSessionId.value = session.id;
    await loadBatchStats(session.id);
    startPollingIfActive();
  } catch (e) {
    message.error('创建失败');
  }
}

async function handleSessionSelect({ key }: { key: number }) {
  stopPolling(); // Switch session stops polling first
  await loadBatchStats(key);
  if (key === activeSessionId.value) {
      startPollingIfActive();
  }
}

async function loadBatchStats(id: number) {
  loading.value = true;
  // 清理旧图表实例，防止持有旧 DOM 引用
  if (pnlChart) { pnlChart.destroy(); pnlChart = null; }
  if (pieChart) { pieChart.destroy(); pieChart = null; }
  
  try {
    const stats = await getBatchStats(id);
    currentStats.value = stats;
  } catch (e) {
    message.error('加载分析数据失败');
  } finally {
    loading.value = false;
    // 等待 v-if 切换完成，DOM 渲染出来后再绘制图表
    nextTick(() => {
        if (currentStats.value) {
            renderCharts(currentStats.value);
        }
    });
  }
}

// 轮询更新（仅当查看的是当前激活的批次时）
function startPollingIfActive() {
    if (pollingInterval) clearInterval(pollingInterval);
    pollingInterval = setInterval(async () => {
        if (currentStats.value && isActiveSession(currentStats.value.batchId)) {
             try {
                 const stats = await getBatchStats(currentStats.value.batchId);
                 currentStats.value = stats;
                 updateCharts(stats);
             } catch(e) {
                 console.error('Polling failed', e);
             }
        }
    }, 3000);
}

function stopPolling() {
    if (pollingInterval) {
        clearInterval(pollingInterval);
        pollingInterval = null;
    }
}

// 监听货币切换
watch(() => globalState.currency, () => {
  if (currentStats.value) {
    if (pnlChart) { pnlChart.destroy(); pnlChart = null; }
    nextTick(() => {
        renderCharts(currentStats.value!);
    });
  }
});

function isActiveSession(id: number) {
    return activeSessionId.value === id;
}

function renderCharts(stats: BatchAnalysisResult) {
    const containerPnl = pnlChartRef.value;
    const containerPie = pieChartRef.value;
    if (!containerPnl || !containerPie) return;

    // 1. PnL Line Chart
    let dataPnl: any[] = [];
    
    if (stats.assetSnapshotHistory && stats.assetSnapshotHistory.length > 0) {
        // 使用净值快照 (NAV)
        const initialAssets = stats.initialTotalAssets || stats.assetSnapshotHistory[0].totalAssets;
        dataPnl = stats.assetSnapshotHistory.map(s => {
            const pnl = s.totalAssets - initialAssets;
            const value = globalState.currency === 'SOL' ? pnl : pnl * globalState.solPriceInUsd;
             return {
                time: formatDate(s.timestamp),
                value: Number(value.toFixed(4)),
                type: 'NAV'
            };
        });
    } else {
        // 降级方案：基于交易记录累加
        let cumulative = 0;
        dataPnl = stats.tradeHistory
            .filter(t => t.tradeType === 'SELL')
            .sort((a, b) => new Date(a.timestamp).getTime() - new Date(b.timestamp).getTime())
            .map(t => {
                cumulative += (t.profit || 0);
                const value = globalState.currency === 'SOL' ? cumulative : cumulative * globalState.solPriceInUsd;
                return {
                    time: formatDate(t.timestamp),
                    value: Number(value.toFixed(4)),
                    profit: t.profit,
                    type: 'TRADE'
                };
            });

        if (dataPnl.length > 0) {
            dataPnl.unshift({ time: formatDate(stats.startTime), value: 0, profit: 0, type: 'START' });
        }
    }

    if (pnlChart) {
        pnlChart.changeData(dataPnl);
    } else {
        pnlChart = new Line(containerPnl, {
            data: dataPnl,
            xField: 'time',
            yField: 'value',
            smooth: true,
            point: { size: 0 }, // 隐藏点，除非 hover，防止密集
            color: '#1890ff',
            yAxis: { title: { text: `累积盈亏 (${globalState.currency})` } },
            tooltip: {
                 formatter: (datum: any) => {
                    let extra = '';
                    if (datum.type === 'TRADE' && datum.profit !== undefined) {
                        extra = ` (本单: ${datum.profit > 0 ? '+' : ''}${formatValue(datum.profit)})`;
                    }
                    return { 
                        name: '累积盈亏', 
                        value: `${datum.value} ${globalState.currency}${extra}` 
                    };
                 }
            },
            annotations: [
                {
                    type: 'line',
                    start: ['min', 0],
                    end: ['max', 0],
                    style: { stroke: '#cf1322', lineDash: [4, 4] },
                },
            ],
        });
        pnlChart.render();
    }
    
    // 2. Win/Loss Pie Chart
    const winCount = stats.tradeHistory.filter(t => t.tradeType === 'SELL' && (t.profit || 0) > 0).length;
    const lossCount = stats.tradeHistory.filter(t => t.tradeType === 'SELL' && (t.profit || 0) <= 0).length;
    
    const dataPie = [
        { type: '盈利', value: winCount },
        { type: '亏损', value: lossCount },
    ];

    if (pieChart) {
        pieChart.changeData(dataPie);
    } else {
        pieChart = new Pie(containerPie, {
            data: dataPie,
            angleField: 'value',
            colorField: 'type',
            radius: 0.8,
            color: ({ type }) => {
                if (type === '盈利') return '#3f8600';
                return '#cf1322';
            },
            label: {
                type: 'outer',
                content: '{name} {percentage}',
            },
            interactions: [{ type: 'element-active' }],
        });
        pieChart.render();
    }
}

function updateCharts(stats: BatchAnalysisResult) {
    if (!pnlChart || !pieChart) return;
    
    // Update PnL
    let dataPnl: any[] = [];
    if (stats.assetSnapshotHistory && stats.assetSnapshotHistory.length > 0) {
        const initialAssets = stats.initialTotalAssets || stats.assetSnapshotHistory[0].totalAssets;
        dataPnl = stats.assetSnapshotHistory.map(s => {
            const pnl = s.totalAssets - initialAssets;
            const value = globalState.currency === 'SOL' ? pnl : pnl * globalState.solPriceInUsd;
             return {
                time: formatDate(s.timestamp),
                value: Number(value.toFixed(4)),
                type: 'NAV'
            };
        });
    } else {
        let cumulative = 0;
        dataPnl = stats.tradeHistory
            .filter(t => t.tradeType === 'SELL')
            .sort((a, b) => new Date(a.timestamp).getTime() - new Date(b.timestamp).getTime())
            .map(t => {
                cumulative += (t.profit || 0);
                const value = globalState.currency === 'SOL' ? cumulative : cumulative * globalState.solPriceInUsd;
                return {
                    time: formatDate(t.timestamp),
                    value: Number(value.toFixed(4)),
                    profit: t.profit,
                    type: 'TRADE'
                };
            });
        if (dataPnl.length > 0) dataPnl.unshift({ time: formatDate(stats.startTime), value: 0, profit: 0, type: 'START' });
    }
    
    pnlChart.changeData(dataPnl);

    // Update Pie
    const winCount = stats.tradeHistory.filter(t => t.tradeType === 'SELL' && (t.profit || 0) > 0).length;
    const lossCount = stats.tradeHistory.filter(t => t.tradeType === 'SELL' && (t.profit || 0) <= 0).length;
    const dataPie = [
        { type: '盈利', value: winCount },
        { type: '亏损', value: lossCount },
    ];
    pieChart.changeData(dataPie);
}

function formatDate(dateStr: string) {
    if (!dateStr) return '';
    const d = new Date(dateStr);
    return d.toLocaleString();
}

function formatJson(json: string) {
    try {
        return JSON.stringify(JSON.parse(json), null, 2);
    } catch {
        return json;
    }
}

function formatDuration(seconds: number | undefined) {
    if (!seconds && seconds !== 0) return '--';
    if (seconds === 9223372036854776000) return '--'; // Long.MAX_VALUE approximation
    if (seconds < 60) return `${seconds}s`;
    const m = Math.floor(seconds / 60);
    const s = seconds % 60;
    return `${m}m ${s}s`;
}

function getWinRateColor(rate: number) {
    if (rate >= 60) return '#3f8600';
    if (rate >= 40) return '#faad14';
    return '#cf1322';
}
</script>

<style scoped>
.sider-header {
  padding: 16px;
  border-bottom: 1px solid #f0f0f0;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.sider-header h3 {
  margin: 0;
  font-size: 16px;
}

.menu-item-content {
  display: flex;
  flex-direction: column;
  justify-content: center;
  line-height: 1.5;
  padding: 8px 0;
}

.session-name {
  font-weight: 500;
}

.session-time {
  font-size: 12px;
  color: #999;
}

.header-section {
  background: white;
  padding: 16px;
  border-radius: 8px;
  margin-bottom: 16px;
  box-shadow: 0 1px 2px rgba(0,0,0,0.05);
}

.title-row {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 8px;
}
.title-row h2 {
    margin: 0;
}

.time-row {
    color: #666;
    margin-bottom: 8px;
}

.json-config {
  background: #f5f5f5;
  padding: 8px;
  border-radius: 4px;
  font-size: 12px;
  max-height: 200px;
  overflow: auto;
}

.chart-card {
    height: 100%;
}

.empty-state {
    display: flex;
    justify-content: center;
    align-items: center;
    height: 100%;
}

.loading-container {
    text-align: center;
    padding: 50px;
}

.mint-text {
  font-family: monospace;
  cursor: pointer;
  color: #1890ff;
}
</style>

