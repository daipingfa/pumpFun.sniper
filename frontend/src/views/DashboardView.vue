<template>
  <div class="dashboard">
    <a-card class="content-card" :bordered="false">
      <a-tabs 
        v-model:activeKey="activeTab" 
        @change="handleTabChange" 
        type="card" 
        size="large"
        class="custom-tabs"
      >
        <a-tab-pane key="realtime">
          <template #tab>
            <span>
              <thunderbolt-outlined />
              实时列表
            </span>
          </template>
          <TokenTable :loading="loading" :tokens="tokens" @refresh="fetchTokens" />
        </a-tab-pane>
        
        <a-tab-pane key="database">
          <template #tab>
            <span>
              <database-outlined />
              历史列表（数据库）
            </span>
          </template>
          <TokenDatabaseTable />
        </a-tab-pane>
        
        <a-tab-pane key="all">
          <template #tab>
            <span>
              <appstore-outlined />
              所有新币
            </span>
          </template>
          <AllTokenTable />
        </a-tab-pane>
        
        <a-tab-pane key="history">
          <template #tab>
            <span>
              <history-outlined />
              交易历史
            </span>
          </template>
          <TradeHistory />
        </a-tab-pane>
      </a-tabs>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import { onMounted, onUnmounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { Column } from '@antv/g2plot';
import { message } from 'ant-design-vue';
import { 
  ThunderboltOutlined, 
  DatabaseOutlined, 
  AppstoreOutlined, 
  HistoryOutlined,
  InfoCircleOutlined 
} from '@ant-design/icons-vue';
import { fetchTokens, type TokenResult } from '../api';
import TokenTable from '../components/TokenTable.vue';
import TokenDatabaseTable from '../components/TokenDatabaseTable.vue';
import AllTokenTable from '../components/AllTokenTable.vue';
import TradeHistory from '../components/TradeHistory.vue';

const router = useRouter();

const tokens = ref<TokenResult[]>([]);
const loading = ref(false);
const activeTab = ref('realtime');
const chartContainer = ref<HTMLDivElement | null>(null);
let chart: Column | null = null;
let refreshInterval: any = null;

const state = reactive({
  riskBuckets: [
    { range: '0-20', value: 0 },
    { range: '21-40', value: 0 },
    { range: '41-60', value: 0 },
    { range: '61-80', value: 0 },
    { range: '81-100', value: 0 }
  ]
});

async function loadData() {
  loading.value = true;
  try {
    const data = await fetchTokens();
    tokens.value = data;
    updateBuckets(data);
    renderChart();
  } finally {
    loading.value = false;
  }
}

function updateBuckets(data: TokenResult[]) {
  state.riskBuckets.forEach(bucket => (bucket.value = 0));
  data.forEach(item => {
    const score = item.finalRiskScore;
    if (score <= 20) state.riskBuckets[0].value += 1;
    else if (score <= 40) state.riskBuckets[1].value += 1;
    else if (score <= 60) state.riskBuckets[2].value += 1;
    else if (score <= 80) state.riskBuckets[3].value += 1;
    else state.riskBuckets[4].value += 1;
  });
}

function renderChart() {
  if (!chartContainer.value) return;
  if (chart) {
    chart.update({ data: state.riskBuckets });
    return;
  }
  chart = new Column(chartContainer.value, {
    data: state.riskBuckets,
    xField: 'range',
    yField: 'value',
    color: '#1677ff',
    columnWidthRatio: 0.6,
    label: {
      position: 'top'
    }
  });
  chart.render();
}

function handleTabChange(key: string) {
  if (key === 'realtime') {
    if (!refreshInterval) {
      refreshInterval = setInterval(loadData, 15_000);
    }
  } else {
    if (refreshInterval) {
      clearInterval(refreshInterval);
      refreshInterval = null;
    }
  }
}

onMounted(() => {
  loadData();
  refreshInterval = setInterval(loadData, 15_000);
});

onUnmounted(() => {
  if (refreshInterval) {
    clearInterval(refreshInterval);
  }
});
</script>

<style scoped>
.dashboard {
  width: 100%;
  padding: 0 8px;
}

.content-card {
  background: transparent;
  padding: 0;
}

.chart-container {
  min-height: 260px;
}

/* 自定义 Tabs 样式 */
:deep(.custom-tabs .ant-tabs-nav) {
  margin-bottom: 16px;
}

:deep(.custom-tabs .ant-tabs-tab) {
  border-radius: 6px 6px 0 0 !important;
  border-bottom: 0 !important;
  margin-right: 4px !important;
  padding: 8px 16px !important;
  transition: all 0.3s;
}

:deep(.custom-tabs .ant-tabs-tab-active) {
  background: #1677ff !important;
  border-color: #1677ff !important;
}

:deep(.custom-tabs .ant-tabs-tab-active .ant-tabs-tab-btn) {
  color: #fff !important;
}

:deep(.custom-tabs .ant-tabs-ink-bar) {
  display: none !important;
}
</style>

