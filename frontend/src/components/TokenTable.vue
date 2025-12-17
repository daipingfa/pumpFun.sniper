<template>
  <a-card title="实时筛选结果" :loading="loading">
    <template #extra>
      <a-space>
        <a-button type="primary" @click="$emit('refresh')">
          刷新
        </a-button>
      </a-space>
    </template>
    <a-table :columns="columns" :data-source="tokens" row-key="mint" :pagination="{ pageSize: 8 }">
      <template #bodyCell="{ column, record }">
        <template v-if="column.key === 'mint'">
          <span class="mono">{{ record.mint }}</span>
        </template>
        <template v-else-if="column.key === 'creator'">
          <span class="mono">{{ record.creator }}</span>
        </template>
        <template v-else-if="column.key === 'liquidity'">
          {{ record.initialLiquidity.toFixed(2) }} SOL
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
            <a-tag v-if="record.errors.length" color="red">
              {{ record.errors.length }} 错
            </a-tag>
            <a-tag v-if="record.warnings.length && !record.errors.length" color="gold">
              {{ record.warnings.length }} 警
            </a-tag>
          </a-space>
        </template>
        <template v-else-if="column.key === 'action'">
          <a-space>
            <a-button type="link" @click="copy(record.mint)">复制合约</a-button>
            <a-button type="link" @click="openExplorer(record.mint)">Solscan</a-button>
          </a-space>
        </template>
      </template>
    </a-table>
  </a-card>
</template>

<script setup lang="ts">
import { message } from 'ant-design-vue';
import type { TokenResult } from '../api';

defineProps<{
  tokens: TokenResult[];
  loading: boolean;
}>();

defineEmits<{
  (e: 'refresh'): void;
}>();

const columns = [
  { title: 'Mint', dataIndex: 'mint', key: 'mint', width: 220 },
  { title: '名称', dataIndex: 'name', key: 'name', width: 140 },
  { title: '符号', dataIndex: 'symbol', key: 'symbol', width: 100 },
  { title: 'Creator', dataIndex: 'creator', key: 'creator', width: 220 },
  { title: '流动性', dataIndex: 'initialLiquidity', key: 'liquidity', width: 120 },
  { title: '风险分', dataIndex: 'finalRiskScore', key: 'risk', width: 110 },
  { title: '标记', key: 'flags', width: 140 },
  { title: '操作', key: 'action', width: 180 }
];

function riskColor(score: number) {
  if (score <= 30) return 'green';
  if (score <= 60) return 'gold';
  return 'red';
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
</script>

<style scoped>
.mono {
  font-family: 'JetBrains Mono', Menlo, Consolas, 'Courier New', monospace;
}
</style>

