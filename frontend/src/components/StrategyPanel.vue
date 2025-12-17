<template>
  <a-card title="自动交易策略" class="strategy-panel">
    <a-form :model="form" layout="vertical" size="small">
      <a-row :gutter="16">
        <a-col :span="12">
          <a-form-item label="自动交易开关">
            <a-switch 
              v-model:checked="form.enabled" 
              checked-children="开启" 
              un-checked-children="关闭" 
              @change="handleChange"
            />
          </a-form-item>
        </a-col>
        <a-col :span="12">
          <a-form-item label="智能趋势止盈 (AI)">
            <a-tooltip title="开启后，使用多因子模型（加速度、波动率、趋势、回调）自动判断止盈点，忽略下方固定止盈设置。">
              <a-switch 
                v-model:checked="form.enableTrendScore" 
                checked-children="AI接管" 
                un-checked-children="固定策略" 
                @change="handleChange"
              />
            </a-tooltip>
          </a-form-item>
        </a-col>
      </a-row>
      
      <a-row :gutter="16">
        <a-col :span="6">
          <a-form-item label="单笔金额 (SOL)">
            <a-input-number v-model:value="form.tradeAmount" :min="0.001" :step="0.01" style="width: 100%" @blur="handleChange" />
          </a-form-item>
        </a-col>
        <a-col :span="6">
          <a-form-item label="最大持仓数">
            <a-input-number v-model:value="form.maxConcurrentTrades" :min="1" :max="50" style="width: 100%" @blur="handleChange" />
          </a-form-item>
        </a-col>
        <a-col :span="6">
          <a-form-item label="总监控限制 (队列+持仓)">
             <a-tooltip title="限制总的监控数量（持仓+波动性观察队列），防止 API 频率过高被限流。">
                <a-input-number v-model:value="form.maxMonitoringItems" :min="1" :max="50" style="width: 100%" @blur="handleChange" />
             </a-tooltip>
          </a-form-item>
        </a-col>
        <a-col :span="6">
          <a-form-item label="最小保留余额 (SOL)">
            <a-input-number v-model:value="form.minBalance" :min="0.01" :step="0.1" style="width: 100%" @blur="handleChange" />
          </a-form-item>
        </a-col>
      </a-row>

      <!-- 滚仓模式配置 -->
      <a-divider style="margin: 8px 0; font-size: 12px; color: #999">滚仓复利模式 (Advanced)</a-divider>
      <a-row :gutter="16">
        <a-col :span="8">
          <a-form-item label="启用滚仓模式">
             <a-switch 
              v-model:checked="form.enableCompoundMode" 
              checked-children="开启" 
              un-checked-children="关闭" 
              @change="handleChange"
            />
          </a-form-item>
        </a-col>
        <a-col :span="8">
           <a-form-item label="触发阈值 (总收益率%)">
            <a-tooltip title="当本轮测试总收益率超过此数值时，触发滚仓模式">
                <a-input-number 
                    v-model:value="form.compoundTriggerProfitPercent" 
                    :min="1" 
                    :step="10" 
                    style="width: 100%" 
                    :disabled="!form.enableCompoundMode"
                    @blur="handleChange" 
                />
            </a-tooltip>
          </a-form-item>
        </a-col>
        <a-col :span="8">
           <a-form-item label="滚仓投入比例 (余额%)">
            <a-tooltip title="触发滚仓后，单笔投入当前余额的百分比">
                <a-input-number 
                    v-model:value="form.compoundTradePercent" 
                    :min="1" 
                    :max="100"
                    :step="5" 
                    style="width: 100%" 
                    :disabled="!form.enableCompoundMode"
                    @blur="handleChange" 
                />
            </a-tooltip>
          </a-form-item>
        </a-col>
      </a-row>
      
      <a-divider style="margin: 8px 0;" />
      
      <a-row :gutter="16">
        <a-col :span="8">
          <a-form-item label="固定止盈 (%)">
            <a-input-number 
              v-model:value="form.takeProfitPercent" 
              :min="1" 
              :step="5" 
              style="width: 100%" 
              :disabled="form.enableTrendScore"
              @blur="handleChange" 
            />
            <div v-if="form.enableTrendScore" style="font-size: 11px; color: #faad14;">AI 已接管止盈</div>
          </a-form-item>
        </a-col>
        <a-col :span="8">
          <a-form-item label="硬止损 (%)">
            <a-input-number v-model:value="form.stopLossPercent" :step="5" style="width: 100%" @blur="handleChange" />
          </a-form-item>
        </a-col>
        <a-col :span="8">
          <a-form-item label="价格停滞超时(秒)">
            <a-input-number v-model:value="form.priceChangeTimeoutSeconds" :min="0" :step="10" style="width: 100%" @blur="handleChange" />
          </a-form-item>
        </a-col>
      </a-row>
    </a-form>
  </a-card>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { message } from 'ant-design-vue';
import { getStrategyConfig, updateStrategyConfig, type StrategyConfig } from '../api';
import { globalState } from '../store';

const form = ref<StrategyConfig>({
  enabled: false,
  tradeAmount: '0.05',
  minBalance: '0.1',
  maxConcurrentTrades: 5,
  maxMonitoringItems: 5, // Default
  takeProfitPercent: 50,
  stopLossPercent: -20,
  priceChangeTimeoutSeconds: 30,
  enableTrendScore: true,
  enableCompoundMode: false,
  compoundTriggerProfitPercent: 50,
  compoundTradePercent: 20
});

async function loadConfig() {
  try {
    const config = await getStrategyConfig();
    form.value = config;
  } catch (error) {
    console.error('获取策略配置失败:', error);
  }
}

async function handleChange() {
  try {
    await updateStrategyConfig(form.value);
    message.success('策略配置已更新');
  } catch (error) {
    console.error('更新策略配置失败:', error);
    message.error('更新策略配置失败');
  }
}

onMounted(() => {
  loadConfig();
});
</script>

<style scoped>
.strategy-panel {
  margin-bottom: 16px;
}
</style>

