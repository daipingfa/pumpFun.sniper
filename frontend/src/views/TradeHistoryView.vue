<template>
  <div class="trade-history">
    <a-card title="交易历史记录" :bordered="false">
      <template #extra>
        <a-button type="primary" @click="refreshData" :loading="loading">刷新</a-button>
      </template>
      
      <a-table 
        :dataSource="history" 
        :columns="columns" 
        :loading="loading"
        :pagination="{ pageSize: 20 }"
        rowKey="orderId"
        size="small"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'tradeType'">
            <a-tag :color="record.tradeType === 'BUY' ? 'green' : 'red'">
              {{ record.tradeType === 'BUY' ? '买入' : '卖出' }}
            </a-tag>
          </template>
          
          <template v-else-if="column.key === 'tokenMint'">
            <a-typography-text copyable>{{ record.tokenMint }}</a-typography-text>
          </template>
          
          <template v-else-if="column.key === 'price'">
            {{ record.price?.toFixed(9) }} SOL
          </template>
          
          <template v-else-if="column.key === 'totalCost'">
            {{ record.totalCost?.toFixed(4) }} SOL
          </template>
          
          <template v-else-if="column.key === 'fee'">
            {{ record.fee?.toFixed(6) }} SOL
          </template>
          
          <template v-else-if="column.key === 'timestamp'">
            {{ formatTime(record.timestamp) }}
          </template>
        </template>
      </a-table>
    </a-card>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { getTradeHistory, type TradeRecord } from '../api';

const loading = ref(false);
const history = ref<TradeRecord[]>([]);

const columns = [
  {
    title: '时间',
    dataIndex: 'timestamp',
    key: 'timestamp',
    width: 180,
  },
  {
    title: '类型',
    dataIndex: 'tradeType',
    key: 'tradeType',
    width: 80,
    align: 'center',
  },
  {
    title: '代币',
    dataIndex: 'tokenMint',
    key: 'tokenMint',
    width: 150,
    ellipsis: true,
  },
  {
    title: '数量',
    dataIndex: 'amount',
    key: 'amount',
    align: 'right',
  },
  {
    title: '价格 (SOL)',
    dataIndex: 'price',
    key: 'price',
    align: 'right',
    width: 120,
  },
  {
    title: '总额 (SOL)',
    dataIndex: 'totalCost',
    key: 'totalCost',
    align: 'right',
    width: 120,
  },
  {
    title: '手续费',
    dataIndex: 'fee',
    key: 'fee',
    align: 'right',
    width: 100,
  },
  {
    title: '订单号',
    dataIndex: 'orderId',
    key: 'orderId',
    width: 150,
    ellipsis: true,
  },
];

function formatTime(timestamp: string) {
  return new Date(timestamp).toLocaleString('zh-CN');
}

async function refreshData() {
  loading.value = true;
  try {
    // 获取最近100条交易记录
    history.value = await getTradeHistory(undefined, 100);
  } catch (error) {
    console.error('获取交易历史失败:', error);
  } finally {
    loading.value = false;
  }
}

onMounted(() => {
  refreshData();
});
</script>

<style scoped>
.trade-history {
  padding: 24px;
}
</style>
