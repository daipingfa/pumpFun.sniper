<template>
  <a-card title="历史筛选结果（数据库）" :loading="loading">
    <template #extra>
      <a-space>
        <a-input-search
          v-model:value="searchKeyword"
          placeholder="搜索名称、合约地址、符号、创建者"
          style="width: 300px"
          @search="handleSearch"
          allow-clear
        >
          <template #prefix>
            <a-select v-model:value="searchType" style="width: 100px" @change="handleSearch">
              <a-select-option value="all">全部</a-select-option>
              <a-select-option value="mint">合约</a-select-option>
              <a-select-option value="name">名称</a-select-option>
              <a-select-option value="symbol">符号</a-select-option>
              <a-select-option value="creator">创建者</a-select-option>
            </a-select>
          </template>
        </a-input-search>
        <a-button type="primary" @click="loadData">刷新</a-button>
      </a-space>
    </template>
    <a-table
      :columns="columns"
      :data-source="tokens"
      row-key="id"
      :pagination="pagination"
      @change="handleTableChange"
    >
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'mint'">
          <span class="mono" :title="record.mint">{{ truncate(record.mint, 20) }}</span>
        </template>
        <template v-else-if="column.key === 'name'">
          <strong>{{ record.name || 'N/A' }}</strong>
          <br />
          <small style="color: #999">{{ record.symbol || 'N/A' }}</small>
        </template>
        <template v-else-if="column.key === 'creator'">
          <span class="mono" :title="record.creator">{{ truncate(record.creator, 20) }}</span>
        </template>
        <template v-else-if="column.key === 'liquidity'">
          {{ record.vSolInBondingCurve?.toFixed(2) || record.initialLiquidity?.toFixed(2) || 'N/A' }} SOL
        </template>
        <template v-else-if="column.key === 'marketcap'">
          {{ record.marketCapSol?.toFixed(2) || 'N/A' }} SOL
        </template>
        <template v-else-if="column.key === 'risk'">
          <a-tag :color="riskColor(record.finalRiskScore)">
            {{ record.finalRiskScore }}
          </a-tag>
        </template>
        <template v-else-if="column.key === 'flags'">
          <a-space>
            <a-tag v-if="record.sellRestricted" color="red">限售</a-tag>
            <a-tag v-if="record.transferFeeDetected" color="orange">税</a-tag>
            <a-tag v-if="record.socialCheckPassed" color="green">社交</a-tag>
            <a-tag v-if="record.holderDistributionPassed" color="green">分布</a-tag>
            <a-tag v-if="record.hasTwitter" color="blue">Twitter</a-tag>
            <a-tag v-if="record.hasTelegram" color="cyan">Telegram</a-tag>
          </a-space>
        </template>
        <template v-else-if="column.key === 'time'">
          {{ formatTime(record.createTime) }}
        </template>
        <template v-else-if="column.key === 'action'">
          <a-space>
            <a-button type="link" size="small" @click="copy(record.mint)">复制</a-button>
            <a-button type="link" size="small" @click="openExplorer(record.mint)">查看</a-button>
          </a-space>
        </template>
      </template>
    </a-table>
  </a-card>
</template>

<script setup lang="ts">
import { ref, reactive, onMounted } from 'vue';
import { message } from 'ant-design-vue';
import { fetchTokensPage, type Token, type PageResult } from '../api';

const tokens = ref<Token[]>([]);
const loading = ref(false);
const searchKeyword = ref('');
const searchType = ref('all');

const pagination = reactive({
  current: 1,
  pageSize: 10,
  total: 0,
  showSizeChanger: true,
  showQuickJumper: true,
  showTotal: (total: number) => `共 ${total} 条记录`,
});

const columns = [
  { title: 'Mint', key: 'mint', width: 220 },
  { title: '名称/符号', key: 'name', width: 150 },
  { title: 'Creator', key: 'creator', width: 220 },
  { title: '流动性', key: 'liquidity', width: 120 },
  { title: '市值', key: 'marketcap', width: 120 },
  { title: '风险分', key: 'risk', width: 100 },
  { title: '标记', key: 'flags', width: 200 },
  { title: '创建时间', key: 'time', width: 180 },
  { title: '操作', key: 'action', width: 120 }
];

async function loadData() {
  loading.value = true;
  try {
    const result: PageResult<Token> = await fetchTokensPage(
      pagination.current,
      pagination.pageSize,
      searchKeyword.value || undefined,
      searchType.value
    );
    tokens.value = result.records;
    pagination.total = result.total;
  } catch (error) {
    console.error('加载数据失败:', error);
    message.error('加载数据失败');
  } finally {
    loading.value = false;
  }
}

function handleSearch() {
  pagination.current = 1;
  loadData();
}

function handleTableChange(pag: any) {
  pagination.current = pag.current;
  pagination.pageSize = pag.pageSize;
  loadData();
}

function riskColor(score: number) {
  if (score <= 30) return 'green';
  if (score <= 60) return 'gold';
  return 'red';
}

function truncate(text: string | undefined, length: number): string {
  if (!text) return 'N/A';
  if (text.length <= length) return text;
  return text.substring(0, length) + '...';
}

function formatTime(time: string | undefined): string {
  if (!time) return 'N/A';
  const date = new Date(time);
  return date.toLocaleString('zh-CN');
}

async function copy(value: string) {
  try {
    await navigator.clipboard.writeText(value);
    message.success('合约地址已复制');
  } catch (err) {
    message.error('复制失败');
  }
}

function openExplorer(mint: string) {
  window.open(`https://solscan.io/token/${mint}`, '_blank');
}

onMounted(() => {
  loadData();
});
</script>

<style scoped>
.mono {
  font-family: 'JetBrains Mono', Menlo, Consolas, 'Courier New', monospace;
  font-size: 12px;
}
</style>

