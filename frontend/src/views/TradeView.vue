<template>
  <div class="trade-view">
    <!-- 顶部工具栏：筛选控制 -->
    <a-card class="control-card" size="small" :bordered="false" style="margin-bottom: 16px">
      <a-space>
        <span class="filter-label">筛选过滤器</span>
        <a-switch 
          v-model:checked="filterEnabled" 
          @change="handleFilterToggle"
          :loading="filterLoading"
          checked-children="启用"
          un-checked-children="禁用"
        />
        <a-tag :color="filterEnabled ? 'green' : 'red'" class="status-tag">
          {{ filterEnabled ? '已启用' : '已禁用' }}
        </a-tag>
        <span class="filter-hint">
          <info-circle-outlined style="margin-right: 4px" />
          {{ filterEnabled ? '将执行所有过滤条件' : '跳过所有过滤条件，显示所有新币' }}
        </span>
      </a-space>
    </a-card>

    <a-row :gutter="16">
      <!-- 左侧：操作与持仓（占主要宽度） -->
      <a-col :span="24" :lg="16">
        <StrategyPanel />
        <PositionList />
      </a-col>
      
      <!-- 右侧：资产趋势与账户信息 -->
      <a-col :span="24" :lg="8">
        <TradePanel />
        <KlineChart style="margin-top: 16px" />
      </a-col>
    </a-row>
  </div>
</template>

<script setup lang="ts">
import { ref, onMounted } from 'vue';
import { message } from 'ant-design-vue';
import { InfoCircleOutlined } from '@ant-design/icons-vue';
import { getFilterStatus, setFilterEnabled } from '../api';

import TradePanel from '../components/TradePanel.vue';
import StrategyPanel from '../components/StrategyPanel.vue';
import KlineChart from '../components/KlineChart.vue';
import PositionList from '../components/PositionList.vue';

const filterEnabled = ref(true);
const filterLoading = ref(false);

async function loadFilterStatus() {
  try {
    const status = await getFilterStatus();
    filterEnabled.value = status.enabled;
  } catch (error) {
    console.error('获取过滤状态失败:', error);
  }
}

async function handleFilterToggle(enabled: boolean) {
  filterLoading.value = true;
  try {
    await setFilterEnabled(enabled);
    message.success(enabled ? '筛选过滤器已启用' : '筛选过滤器已禁用');
  } catch (error) {
    console.error('设置过滤状态失败:', error);
    message.error('设置过滤状态失败');
    // 恢复原状态
    filterEnabled.value = !enabled;
  } finally {
    filterLoading.value = false;
  }
}

onMounted(() => {
  loadFilterStatus();
});
</script>

<style scoped>
.trade-view {
  padding: 16px;
}

.control-card {
  background: #fff;
  border-radius: 8px;
  box-shadow: 0 1px 2px 0 rgba(0, 0, 0, 0.03);
}

.filter-label {
  font-weight: 500;
  color: #1f1f1f;
}

.filter-hint {
  color: #8c8c8c;
  font-size: 13px;
  margin-left: 8px;
  display: flex;
  align-items: center;
}
</style>

