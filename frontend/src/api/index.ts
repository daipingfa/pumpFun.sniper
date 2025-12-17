/**
 * API 模块统一导出
 * 
 * 所有 API 都经过统一的 HTTP 客户端，包含：
 * - 请求/响应拦截器
 * - 统一错误处理
 * - 类型安全
 */

// HTTP 客户端和通用类型
export { default as client, type ApiResponse, type PageResult } from './client';

// 代币相关 API
export {
  // 类型
  type TokenResult,
  type Token,
  type AllToken,
  type AllTokenStatistics,
  type FilterStatus,
  // 实时代币
  fetchTokens,
  clearTokens,
  // 数据库代币
  fetchTokensPage,
  searchTokens,
  getTokenByMint,
  getRecentTokens,
  // 所有新币
  fetchAllTokensPage,
  searchAllTokens,
  getAllTokenByMint,
  getRecentAllTokens,
  getAllTokenStatistics,
  // 过滤器
  getFilterStatus,
  setFilterEnabled,
} from './token';

// 交易相关 API
export {
  // 类型
  type TradeResult,
  type Position,
  type TradeRecord,
  type AccountBalance,
  type TradePlatform,
  type StrategyConfig,
  // 策略配置
  getStrategyConfig,
  updateStrategyConfig,
  // 平台管理
  getCurrentPlatform,
  switchPlatform,
  // 交易操作
  buyToken,
  sellToken,
  // 持仓查询
  getPosition,
  getAllPositions,
  // 余额管理
  getBalance,
  setMockBalance,
  // 价格查询
  getTokenPrice,
  getSolPriceInUsd,
  // 交易历史
  getTradeHistory,
  clearTradeHistory,
} from './trade';
