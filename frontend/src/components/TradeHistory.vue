<template>
  <a-card title="交易记录" class="trade-history" size="small">
    <template #extra>
      <a-space>
        <a-select
          v-model:value="tradeTypeFilter"
          style="width: 100px"
          size="small"
          @change="loadHistory"
        >
          <a-select-option value="ALL">全部类型</a-select-option>
          <a-select-option value="BUY">仅买入</a-select-option>
          <a-select-option value="SELL">仅卖出</a-select-option>
        </a-select>
        <a-select
          v-model:value="profitFilter"
          style="width: 120px"
          size="small"
          @change="loadHistory"
        >
          <a-select-option :value="0">全部记录</a-select-option>
          <a-select-option :value="1">仅看盈利</a-select-option>
          <a-select-option :value="2">仅看亏损</a-select-option>
        </a-select>
        <a-input-search
          v-model:value="searchKeyword"
          placeholder="搜索代币合约"
          style="width: 200px"
          size="small"
          @search="loadHistory"
        />
        <a-button size="small" @click="loadHistory">刷新</a-button>
        <a-button size="small" danger @click="handleClearHistory">清空历史</a-button>
      </a-space>
    </template>
    
    <a-table 
      :columns="columns" 
      :data-source="history" 
      :loading="loading"
      :pagination="{ 
        pageSizeOptions: ['10', '20', '50', '100', '500'],
        showSizeChanger: true,
        showQuickJumper: true,
        defaultPageSize: 20,
        showTotal: (total) => `共 ${total} 条`
      }"
      size="small"
      row-key="orderId"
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
        
        <template v-else-if="column.key === 'price'">
          {{ formatPrice(record.price) }}
        </template>
        
        <template v-else-if="column.key === 'totalCost'">
          {{ formatValue(record.totalCost) }}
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

        <template v-else-if="column.key === 'profitPercent'">
          <div v-if="record.tradeType === 'SELL'">
            <span v-if="record.profitPercent !== undefined && record.profitPercent !== null"
              :style="{ color: record.profitPercent >= 0 ? '#52c41a' : '#ff4d4f', fontWeight: 'bold' }">
              {{ record.profitPercent >= 0 ? '+' : '' }}{{ record.profitPercent.toFixed(2) }}%
            </span>
            <span v-else style="color: #999; font-style: italic;">N/A</span>
          </div>
          <span v-else>--</span>
        </template>
        
        <template v-else-if="column.key === 'timestamp'">
          {{ new Date(record.timestamp).toLocaleString() }}
        </template>
      </template>
    </a-table>
  </a-card>
</template>

<script setup lang="ts">
import { ref, onMounted, computed } from 'vue';
import { getTradeHistory, clearTradeHistory, type TradeRecord } from '../api';
import { message, Modal } from 'ant-design-vue';
import { globalState, formatPrice, formatValue } from '../store';

const history = ref<TradeRecord[]>([]);
const loading = ref(false);
const searchKeyword = ref('');
const profitFilter = ref(0);
const tradeTypeFilter = ref('ALL');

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
    width: 320,
  },
  {
    title: '数量',
    dataIndex: 'amount',
    key: 'amount',
    width: 120,
  },
  {
    title: `价格 (${globalState.currency})`,
    key: 'price',
    width: 140,
  },
  {
    title: `总额 (${globalState.currency})`,
    key: 'totalCost',
    width: 140,
  },
  {
    title: `盈亏 (${globalState.currency})`,
    key: 'profit',
    width: 140,
  },
  {
    title: '收益率',
    key: 'profitPercent',
    width: 110,
  },
  {
    title: '手续费',
    dataIndex: 'fee',
    key: 'fee',
    width: 100,
  }
]);

async function loadHistory() {
  loading.value = true;
  try {
    // 增加查询数量限制，获取更多历史记录（临时方案：全量拉取交由前端分页）
    history.value = await getTradeHistory(
      searchKeyword.value || undefined, 
      tradeTypeFilter.value, 
      profitFilter.value, 
      10000
    );
  } catch (error) {
    console.error('加载交易历史失败:', error);
  } finally {
    loading.value = false;
  }
}

async function handleClearHistory() {
  Modal.confirm({
    title: '确认清空历史',
    content: '确定要清空所有模拟交易历史吗？此操作不可恢复。',
    okText: '确认清空',
    okType: 'danger',
    cancelText: '取消',
    onOk: async () => {
      try {
        await clearTradeHistory();
        message.success('交易历史已清空');
        loadHistory();
      } catch (error) {
        console.error('清空失败:', error);
        message.error('清空失败');
      }
    }
  });
}

onMounted(() => {
  loadHistory();
  // 每10秒自动刷新
  setInterval(loadHistory, 10000);
});
</script>

<style scoped>
.trade-history {
  margin-top: 16px;
}
.mint-text {
  font-family: monospace;
  cursor: pointer;
}
</style>

