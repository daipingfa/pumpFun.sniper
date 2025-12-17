<template>
  <a-card title="账户信息" class="trade-panel">
    <template #extra>
      <a-space>
        <span>平台：</span>
        <a-select v-model:value="currentPlatform" style="width: 100px" size="small" @change="handlePlatformChange">
          <a-select-option value="mock">模拟盘</a-select-option>
          <a-select-option value="okx" disabled>OKX</a-select-option>
          <a-select-option value="binance" disabled>币安</a-select-option>
        </a-select>
        <a-tag :color="platformAvailable ? 'green' : 'red'">
          {{ platformAvailable ? '在线' : '离线' }}
        </a-tag>
        <a-button v-if="currentPlatform === 'mock'" type="link" size="small" @click="showRechargeModal">
          充值/重置
        </a-button>
      </a-space>
    </template>
    
    <a-row :gutter="16">
      <a-col :span="24">
        <a-statistic 
          :title="`总资产 (${globalState.currency})`" 
          :value="totalAssets"
          class="highlight-stat"
        >
          <template #formatter>
            {{ formatValue(totalAssets) }}
          </template>
          <template #suffix>
            <span class="asset-trend" :class="profitLoss >= 0 ? 'up' : 'down'">
              {{ profitLoss >= 0 ? '+' : '' }}{{ formatValue(profitLoss) }} 
              ({{ profitLoss >= 0 ? '+' : '' }}{{ profitLossPercent.toFixed(2) }}%)
            </span>
          </template>
        </a-statistic>
      </a-col>
      <a-col :span="24" style="margin-top: 16px">
        <a-statistic 
          :title="`可用余额 (${globalState.currency})`" 
          :value="balance"
        >
          <template #formatter>
            {{ formatValue(balance) }}
          </template>
        </a-statistic>
      </a-col>
    </a-row>

    <!-- 充值弹窗 -->
    <a-modal
      v-model:visible="rechargeVisible"
      title="重置模拟盘余额"
      @ok="handleRecharge"
      :confirmLoading="recharging"
    >
      <a-form layout="vertical">
        <a-form-item :label="`设置余额 (${globalState.currency})`">
          <a-input-number v-model:value="rechargeAmount" :min="0" :precision="4" style="width: 100%" />
          <div class="ant-form-item-extra">
            {{ globalState.currency === 'USD' ? `将按汇率 (1 SOL ≈ $${globalState.solPriceInUsd.toFixed(2)}) 转换为 SOL 存入` : '这将直接重置您的账户余额 (SOL)' }}
          </div>
        </a-form-item>
      </a-form>
    </a-modal>
  </a-card>
</template>

<script setup lang="ts">
import { ref, onMounted, onUnmounted } from 'vue';
import { message } from 'ant-design-vue';
import { 
  getCurrentPlatform, 
  switchPlatform, 
  getBalance, 
  getAllPositions,
  setMockBalance
} from '../api';
import { globalState, formatValue } from '../store';

const currentPlatform = ref('mock');
const platformAvailable = ref(true);
const balance = ref(0);
const totalAssets = ref(0);
const profitLoss = ref(0);
const profitLossPercent = ref(0);

// 充值相关
const rechargeVisible = ref(false);
const rechargeAmount = ref(100);
const recharging = ref(false);

let refreshInterval: any = null;

function showRechargeModal() {
  rechargeAmount.value = 100;
  rechargeVisible.value = true;
}

async function handleRecharge() {
  if (rechargeAmount.value < 0) {
    message.error('金额不能为负');
    return;
  }
  
  recharging.value = true;
  try {
    let amountInSol = rechargeAmount.value;
    if (globalState.currency === 'USD') {
        const rate = Number(globalState.solPriceInUsd);
        if (rate > 0) {
            amountInSol = rechargeAmount.value / rate;
        } else {
            message.error('无法获取有效汇率，请切换回 SOL 模式充值');
            recharging.value = false;
            return;
        }
    }

    await setMockBalance(amountInSol);
    message.success('余额设置成功');
    rechargeVisible.value = false;
    await loadBalance();
  } catch (error) {
    console.error('设置余额失败:', error);
    message.error('设置余额失败');
  } finally {
    recharging.value = false;
  }
}

async function loadPlatformInfo() {
  try {
    const info = await getCurrentPlatform();
    currentPlatform.value = info.platform;
    platformAvailable.value = info.available;
  } catch (error) {
    console.error('获取平台信息失败:', error);
  }
}

async function handlePlatformChange() {
  try {
    const result = await switchPlatform(currentPlatform.value);
    if (result.success) {
      message.success(`已切换到${result.displayName}`);
      await loadBalance();
    } else {
      message.error(result.error || '切换失败');
    }
  } catch (error) {
    console.error('切换平台失败:', error);
    message.error('切换平台失败');
  }
}

async function loadBalance() {
  try {
    const { balance: b } = await getBalance();
    balance.value = b;
    
    // 计算总资产
    const positions = await getAllPositions();
    const positionValue = positions.reduce((sum, p) => sum + (p.marketValue || 0), 0);
    totalAssets.value = balance.value + positionValue;
    
    // 计算盈亏（假设初始资金100 SOL）
    const initialBalance = 100;
    profitLoss.value = totalAssets.value - initialBalance;
    profitLossPercent.value = (profitLoss.value / initialBalance) * 100;
  } catch (error) {
    console.error('加载余额失败:', error);
  }
}

onMounted(() => {
  loadPlatformInfo();
  loadBalance();
  refreshInterval = setInterval(loadBalance, 5000); // 每5秒刷新余额
});

onUnmounted(() => {
  if (refreshInterval) {
    clearInterval(refreshInterval);
  }
});
</script>

<style scoped>
.trade-panel {
  margin-bottom: 16px;
}

.highlight-stat :deep(.ant-statistic-content-value) {
  font-size: 32px;
  font-weight: bold;
  color: #1677ff;
}

.asset-trend {
  font-size: 14px;
  margin-left: 8px;
  font-weight: normal;
}

.asset-trend.up {
  color: #52c41a;
}

.asset-trend.down {
  color: #ff4d4f;
}
</style>

