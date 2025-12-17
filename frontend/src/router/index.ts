import { createRouter, createWebHistory } from 'vue-router';
import DashboardView from '../views/DashboardView.vue';
import TradeView from '../views/TradeView.vue';
import AnalysisView from '../views/AnalysisView.vue';

const routes = [
  {
    path: '/',
    name: 'Dashboard',
    component: DashboardView,
    meta: { title: '仪表板' }
  },
  {
    path: '/trade',
    name: 'Trade',
    component: TradeView,
    meta: { title: '交易中心' }
  },
  {
    path: '/analysis',
    name: 'Analysis',
    component: AnalysisView,
    meta: { title: '交易分析' }
  }
];

const router = createRouter({
  history: createWebHistory(),
  routes
});

export default router;

