<template>
  <a-layout class="app-layout">
    <a-layout-header class="app-header">
      <div class="header-content">
        <div class="logo" @click="router.push('/')">
          <rocket-two-tone two-tone-color="#1677ff" style="font-size: 24px; margin-right: 8px;" />
          <span class="brand-text">Pump.fun Sniper</span>
        </div>
        
        <a-menu
          v-model:selectedKeys="selectedKeys"
          mode="horizontal"
          class="nav-menu"
          @click="handleMenuClick"
        >
          <a-menu-item key="dashboard">
            <template #icon>
              <dashboard-outlined />
            </template>
            <span>数据中心</span>
          </a-menu-item>
          <a-menu-item key="trade">
            <template #icon>
              <stock-outlined />
            </template>
            <span>交易中心</span>
          </a-menu-item>
          <a-menu-item key="analysis">
            <template #icon>
              <fund-projection-screen-outlined />
            </template>
            <span>交易分析</span>
          </a-menu-item>
        </a-menu>

        <div class="currency-switch">
          <a-switch 
            :checked="globalState.currency === 'USD'" 
            @change="toggleCurrency"
            checked-children="USD" 
            un-checked-children="SOL"
          />
          <span class="rate-info" v-if="globalState.currency === 'USD'">
            1 SOL ≈ ${{ globalState.solPriceInUsd.toFixed(2) }}
          </span>
        </div>
      </div>
    </a-layout-header>
    
    <a-layout-content class="app-content">
      <div class="content-wrapper">
        <router-view v-slot="{ Component }">
          <transition name="fade" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </div>
    </a-layout-content>
  </a-layout>
</template>

<script setup lang="ts">
import { ref, watch, onMounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { 
  RocketTwoTone, 
  DashboardOutlined, 
  StockOutlined,
  FundProjectionScreenOutlined,
  DollarCircleOutlined
} from '@ant-design/icons-vue';
import { globalState, toggleCurrency, initCurrency } from './store';

const route = useRoute();
const router = useRouter();
const selectedKeys = ref<string[]>([]);

onMounted(() => {
  initCurrency();
});

// 根据当前路由设置选中的菜单项
watch(
  () => route.path,
  (path) => {
    if (path === '/trade') {
      selectedKeys.value = ['trade'];
    } else if (path === '/analysis') {
      selectedKeys.value = ['analysis'];
    } else {
      selectedKeys.value = ['dashboard'];
    }
  },
  { immediate: true }
);

function handleMenuClick({ key }: { key: string }) {
  if (key === 'dashboard') {
    router.push('/');
  } else if (key === 'trade') {
    router.push('/trade');
  } else if (key === 'analysis') {
    router.push('/analysis');
  }
}
</script>

<style scoped>
.app-layout {
  min-height: 100vh;
  background: #f0f2f5;
}

.app-header {
  position: fixed;
  z-index: 1000;
  width: 100%;
  background: #ffffff;
  padding: 0 24px;
  box-shadow: 0 2px 8px rgba(0, 0, 0, 0.06);
  display: flex;
  align-items: center;
  height: 64px;
}

.header-content {
  width: 100%;
  max-width: 98%;
  margin: 0 auto;
  display: flex;
  justify-content: space-between;
  align-items: center;
}

.logo {
  display: flex;
  align-items: center;
  cursor: pointer;
  transition: opacity 0.3s;
}

.logo:hover {
  opacity: 0.8;
}

.brand-text {
  font-size: 20px;
  font-weight: 700;
  background: linear-gradient(45deg, #1677ff, #4096ff);
  -webkit-background-clip: text;
  -webkit-text-fill-color: transparent;
  letter-spacing: 0.5px;
}

.nav-menu {
  line-height: 62px;
  border-bottom: none;
  background: transparent;
  min-width: 240px;
  justify-content: flex-end;
  flex: 1;
}

.currency-switch {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-left: 24px;
}

.rate-info {
  font-size: 12px;
  color: #666;
  white-space: nowrap;
}

:deep(.nav-menu .ant-menu-item) {
  font-size: 15px;
  font-weight: 500;
  margin: 0 8px;
  top: 0;
}

:deep(.nav-menu .ant-menu-item-selected) {
  color: #1677ff;
}

:deep(.nav-menu .ant-menu-item::after) {
  border-bottom-width: 3px;
}

.app-content {
  margin-top: 64px; /* Header height */
  padding: 24px;
  min-height: calc(100vh - 64px);
}

.content-wrapper {
  max-width: 98%;
  margin: 0 auto;
}

/* 页面切换动画 */
.fade-enter-active,
.fade-leave-active {
  transition: opacity 0.2s ease;
}

.fade-enter-from,
.fade-leave-to {
  opacity: 0;
}
</style>

