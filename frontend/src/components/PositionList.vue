<template>
    <a-card title="持仓列表" :loading="loading">
      <template #extra>
        <a-space>
          <a-button v-if="positions.length > 0" type="primary" danger size="small" @click="handleSellAll">
            一键清仓
          </a-button>
          <a-button v-if="selectedRowKeys.length > 0" type="default" danger size="small" @click="handleBatchSell">
            批量卖出 ({{ selectedRowKeys.length }})
          </a-button>
        </a-space>
      </template>
      <a-table
        :columns="columns"
        :data-source="positions"
        :pagination="false"
        row-key="tokenMint"
        size="small"
        :scroll="{ x: 1400 }"
        :row-selection="{ selectedRowKeys: selectedRowKeys, onChange: onSelectChange }"
      >
        <template #bodyCell="{ column, record }">
          <template v-if="column.key === 'tokenMint'">
            <span 
              class="mono copyable" 
              :title="'点击复制: ' + record.tokenMint" 
              @click="copyToClipboard(record.tokenMint)"
            >
              {{ record.tokenMint }}
            </span>
          </template>
        <template v-else-if="column.key === 'duration'">
          <span style="font-variant-numeric: tabular-nums;">
             {{ durationMap[record.tokenMint] || '--' }}
          </span>
        </template>
        <template v-else-if="column.key === 'trendScore'">
          <a-tag :color="getScoreColor(record.trendScore)">
            {{ record.trendScore ? record.trendScore.toFixed(1) : '-' }}
          </a-tag>
        </template>
        <template v-else-if="column.key === 'pullback'">
          <span style="color: #666; font-size: 12px;">
            {{ getPullback(record) }}
          </span>
        </template>
        <template v-else-if="column.key === 'amount'">
          {{ record.amount.toFixed(6) }}
        </template>
        <template v-else-if="column.key === 'avgPrice'">
          {{ formatPrice(record.avgPrice) }}
        </template>
        <template v-else-if="column.key === 'currentPrice'">
          <span :style="{ color: record.currentPrice >= record.avgPrice ? '#52c41a' : '#ff4d4f', fontWeight: 'bold' }">
            {{ formatPrice(record.currentPrice) }}
          </span>
        </template>
        <template v-else-if="column.key === 'marketValue'">
          {{ formatValue(record.marketValue) }}
        </template>
        <template v-else-if="column.key === 'profitLoss'">
          <span :style="{ color: (record.profitLoss || 0) >= 0 ? '#52c41a' : '#ff4d4f' }">
            {{ (record.profitLoss || 0) >= 0 ? '+' : '' }}{{ formatValue(record.profitLoss || 0) }}
            <br />
            <small>({{ (record.profitLoss || 0) >= 0 ? '+' : '' }}{{ (record.profitLossPercent || 0).toFixed(2) }}%)</small>
          </span>
        </template>
        <template v-else-if="column.key === 'action'">
          <a-space>
            <a-button type="link" size="small" @click="handleSell(record, false)">部分卖出</a-button>
            <a-button type="link" size="small" danger @click="handleSell(record, true)">全部卖出</a-button>
          </a-space>
        </template>
      </template>
    </a-table>
  </a-card>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted, computed } from 'vue';
import { message, Modal } from 'ant-design-vue';
import { getAllPositions, sellToken } from '../api';
import type { Position } from '../api';
import SockJS from 'sockjs-client';
import { Client } from '@stomp/stompjs';
import { globalState, formatPrice, formatValue } from '../store';

const positions = ref<Position[]>([]);
const loading = ref(false);
const wsConnected = ref(false);
let stompClient: Client | null = null;
const durationMap = ref<Record<string, string>>({});
let timer: any = null;

// 多选相关
const selectedRowKeys = ref<string[]>([]);
const onSelectChange = (keys: string[]) => {
  selectedRowKeys.value = keys;
};

const columns = computed(() => [
  { title: '代币合约', key: 'tokenMint', width: 350, fixed: 'left' },
  { title: '持仓时长', key: 'duration', width: 100 },
  { title: '趋势评分', key: 'trendScore', width: 100 },
  { title: '符号', dataIndex: 'tokenSymbol', key: 'symbol', width: 80 },
  { title: '持仓数量', key: 'amount', width: 120 },
  { title: `成本价 (${globalState.currency})`, key: 'avgPrice', width: 120 },
  { title: `当前价 (${globalState.currency})`, key: 'currentPrice', width: 120 },
  { title: '回撤', key: 'pullback', width: 100 },
  { title: `市值 (${globalState.currency})`, key: 'marketValue', width: 100 },
  { title: `盈亏 (${globalState.currency})`, key: 'profitLoss', width: 150 },
  { title: '操作', key: 'action', width: 150, fixed: 'right' }
]);

function getScoreColor(score: number | undefined) {
  if (score === undefined) return '#999';
  if (score >= 70) return '#52c41a'; // 强
  if (score >= 50) return '#1890ff'; // 中
  if (score >= 30) return '#faad14'; // 弱
  return '#ff4d4f'; // 崩盘
}

function getPullback(record: Position) {
  if (!record.highestPrice || record.highestPrice <= 0 || !record.currentPrice) return '0.00%';
  const pullback = (record.highestPrice - record.currentPrice) / record.highestPrice * 100;
  return pullback.toFixed(2) + '%';
}

function updateDurations() {
  const now = Date.now();
  const map: Record<string, string> = {};
  positions.value.forEach(p => {
    if (p.entryTime) {
      const diff = Math.floor((now - p.entryTime) / 1000);
      if (diff < 60) {
        map[p.tokenMint] = `${diff}s`;
      } else {
        const m = Math.floor(diff / 60);
        const s = diff % 60;
        map[p.tokenMint] = `${m}m ${s.toString().padStart(2, '0')}s`;
      }
    }
  });
  durationMap.value = map;
}

// 连接WebSocket
function connectWebSocket() {
  try {
    const socket = new SockJS('/ws/kline');
    stompClient = new Client({
      webSocketFactory: () => socket,
      reconnectDelay: 5000,
      heartbeatIncoming: 4000,
      heartbeatOutgoing: 4000,
      onConnect: () => {
        console.log('PositionList: WebSocket连接成功');
        wsConnected.value = true;
        
        // 订阅实时持仓更新
        stompClient?.subscribe('/topic/positions', (message) => {
          try {
            const data: Position[] = JSON.parse(message.body);
            // 使用新数据更新，保持反应灵敏
            positions.value = data;
          } catch (e) {
            console.error('解析持仓数据失败:', e);
          }
        });
      },
      onDisconnect: () => {
        console.log('PositionList: WebSocket断开连接');
        wsConnected.value = false;
      },
      onStompError: (frame) => {
        console.error('PositionList: STOMP错误:', frame);
        wsConnected.value = false;
      }
    });
    
    stompClient.activate();
  } catch (e) {
    console.error('WebSocket连接失败:', e);
    wsConnected.value = false;
  }
}

async function loadPositions() {
  // 如果WebSocket已连接，则不需要轮询加载，除非是首次加载
  if (positions.value.length === 0 || !wsConnected.value) {
    loading.value = true;
    try {
      positions.value = await getAllPositions();
    } catch (error) {
      console.error('加载持仓失败:', error);
      message.error('加载持仓失败');
    } finally {
      loading.value = false;
    }
  }
}

function truncate(text: string, length: number): string {
  if (!text) return 'N/A';
  if (text.length <= length) return text;
  return text.substring(0, length) + '...';
}

function copyToClipboard(text: string) {
  navigator.clipboard.writeText(text).then(() => {
    message.success('合约地址已复制');
  }).catch(err => {
    console.error('复制失败:', err);
    message.error('复制失败');
  });
}

async function handleBatchSell() {
  if (selectedRowKeys.value.length === 0) return;
  
  Modal.confirm({
    title: '确认批量卖出',
    content: `您确定要卖出选中的 ${selectedRowKeys.value.length} 个代币吗？此操作不可撤销。`,
    okText: '确认卖出',
    okType: 'danger',
    cancelText: '取消',
    onOk: async () => {
      try {
        const promises = selectedRowKeys.value.map(mint => sellToken(mint));
        await Promise.all(promises);
        message.success('批量卖出指令已发送');
        selectedRowKeys.value = []; // 清空选中
        await loadPositions();
      } catch (error) {
        console.error('批量卖出失败:', error);
        message.error('批量卖出部分或全部失败');
      }
    }
  });
}

async function handleSellAll() {
  if (positions.value.length === 0) return;
  
  Modal.confirm({
    title: '危险：确认一键清仓',
    content: `您确定要卖出当前所有 ${positions.value.length} 个持仓吗？此操作将清空您的所有仓位，且不可撤销！`,
    okText: '确认清仓',
    okType: 'danger',
    cancelText: '取消',
    onOk: async () => {
      try {
        // 遍历所有持仓进行卖出
        // 注意：如果持仓非常多，应该后端提供一个 /sell-all 接口
        // 这里前端循环调用作为临时方案
        const promises = positions.value.map(p => sellToken(p.tokenMint));
        await Promise.all(promises);
        message.success('清仓指令已发送');
        // 立即清空前端列表，避免等待WebSocket延迟
        positions.value = [];
        await loadPositions();
      } catch (error) {
        console.error('清仓失败:', error);
        message.error('清仓部分或全部失败');
      }
    }
  });
}

function handleSell(position: Position, sellAll: boolean) {
  if (sellAll) {
    Modal.confirm({
      title: '确认卖出',
      content: `确定要全部卖出 ${position.tokenSymbol || position.tokenMint} 吗？`,
      onOk: async () => {
        try {
          const result = await sellToken(position.tokenMint);
          if (result.success) {
            message.success('卖出成功！');
            await loadPositions();
          } else {
            message.error(result.errorMessage || '卖出失败');
          }
        } catch (error: any) {
          message.error(error.response?.data?.message || '卖出失败');
        }
      }
    });
  } else {
    // 使用简单的 prompt 输入卖出数量
    const amountStr = prompt(`请输入卖出数量 (当前持仓: ${position.amount.toFixed(6)})`);
    if (!amountStr) {
      return; // 用户取消
    }
    
    const sellAmount = parseFloat(amountStr);
    if (isNaN(sellAmount) || sellAmount <= 0) {
      message.warning('请输入有效的卖出数量');
      return;
    }
    if (sellAmount > position.amount) {
      message.warning('卖出数量不能超过持仓数量');
      return;
    }
    
    // 确认卖出
    Modal.confirm({
      title: '确认卖出',
      content: `确定要卖出 ${sellAmount.toFixed(6)} 个代币吗？`,
      onOk: async () => {
        try {
          const result = await sellToken(position.tokenMint, sellAmount);
          if (result.success) {
            message.success('卖出成功！');
            await loadPositions();
          } else {
            message.error(result.errorMessage || '卖出失败');
          }
        } catch (error: any) {
          message.error(error.response?.data?.message || '卖出失败');
        }
      }
    });
  }
}

onMounted(() => {
  loadPositions();
  connectWebSocket();
  timer = setInterval(updateDurations, 1000);
});

onUnmounted(() => {
  if (stompClient) {
    stompClient.deactivate();
  }
  if (timer) clearInterval(timer);
});
</script>

<style scoped>
.mono {
  font-family: 'JetBrains Mono', Menlo, Consolas, 'Courier New', monospace;
  font-size: 12px;
}

.copyable {
  cursor: pointer;
  transition: color 0.2s;
}

.copyable:hover {
  color: #1677ff;
  text-decoration: underline;
}
</style>

