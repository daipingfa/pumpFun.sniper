/**
 * 交易相关 API
 */
import client from './client';

// 交易结果类型
export interface TradeResult {
  success: boolean;
  orderId?: string;
  tokenMint: string;
  tradeType: 'BUY' | 'SELL';
  amount: number;
  price: number;
  totalCost: number;
  fee: number;
  timestamp: string;
  errorMessage?: string;
  balanceAfter?: number;
}

// 持仓类型
export interface Position {
  tokenMint: string;
  tokenSymbol?: string;
  tokenName?: string;
  amount: number;
  avgPrice: number;
  currentPrice: number;
  totalCost: number;
  marketValue: number;
  profitLoss: number;
  profitLossPercent: number;
  unrealizedPnl: number;
  trendScore?: number;
  highestPrice?: number;
  entryTime?: number;
}

// 交易记录类型
export interface TradeRecord {
  orderId: string;
  tokenMint: string;
  tokenSymbol?: string;
  tradeType: 'BUY' | 'SELL';
  amount: number;
  price: number;
  totalCost: number;
  fee: number;
  timestamp: string;
  platform: string;
  profit?: number;
  profitPercent?: number;
}

// 账户余额类型
export interface AccountBalance {
  id?: number;
  balance: number;
  positionValue: number;
  totalAssets: number;
  profitLoss: number;
  profitLossPercent: number;
  snapshotTime: string;
  platform: string;
}

// 交易平台类型
export interface TradePlatform {
  platform: string;
  displayName: string;
  available: boolean;
}

// 策略配置类型
export interface StrategyConfig {
  enabled: boolean;
  tradeAmount: string;
  minBalance: string;
  maxConcurrentTrades: number;
  maxMonitoringItems?: number;
  takeProfitPercent: number;
  stopLossPercent: number;
  priceChangeTimeoutSeconds: number;
  enableTrendScore: boolean;
  enableCompoundMode?: boolean;
  compoundTriggerProfitPercent?: number;
  compoundTradePercent?: number;
}

// ==================== 策略配置 API ====================

/**
 * 获取策略配置
 */
export async function getStrategyConfig(): Promise<StrategyConfig> {
  const { data } = await client.get<StrategyConfig>('/trade/strategy');
  return data;
}

/**
 * 更新策略配置
 */
export async function updateStrategyConfig(config: StrategyConfig): Promise<StrategyConfig> {
  const { data } = await client.post<StrategyConfig>('/trade/strategy', config);
  return data;
}

// ==================== 平台管理 API ====================

/**
 * 获取当前交易平台
 */
export async function getCurrentPlatform(): Promise<TradePlatform> {
  const { data } = await client.get<TradePlatform>('/trade/platform');
  return data;
}

/**
 * 切换交易平台
 */
export async function switchPlatform(platform: string): Promise<{ 
  success: boolean; 
  platform?: string; 
  displayName?: string; 
  error?: string 
}> {
  const { data } = await client.post('/trade/platform/switch', null, {
    params: { platform }
  });
  return data;
}

// ==================== 交易操作 API ====================

/**
 * 买入代币
 */
export async function buyToken(tokenMint: string, solAmount: number): Promise<TradeResult> {
  const { data } = await client.post<TradeResult>('/trade/buy', null, {
    params: { tokenMint, solAmount: solAmount.toString() }
  });
  return data;
}

/**
 * 卖出代币
 */
export async function sellToken(tokenMint: string, tokenAmount?: number): Promise<TradeResult> {
  const params: Record<string, string> = { tokenMint };
  if (tokenAmount !== undefined) {
    params.tokenAmount = tokenAmount.toString();
  }
  const { data } = await client.post<TradeResult>('/trade/sell', null, { params });
  return data;
}

// ==================== 持仓查询 API ====================

/**
 * 查询单个持仓
 */
export async function getPosition(tokenMint?: string): Promise<Position> {
  const { data } = await client.get<Position>('/trade/position', {
    params: tokenMint ? { tokenMint } : {}
  });
  return data;
}

/**
 * 查询所有持仓
 */
export async function getAllPositions(): Promise<Position[]> {
  const { data } = await client.get<Position[]>('/trade/positions');
  return data;
}

// ==================== 余额管理 API ====================

/**
 * 查询余额
 */
export async function getBalance(): Promise<{ balance: number; platform: string }> {
  const { data } = await client.get('/trade/balance');
  return data;
}

/**
 * 设置模拟盘余额
 */
export async function setMockBalance(amount: number): Promise<{ 
  success: boolean; 
  balance?: number; 
  error?: string 
}> {
  const { data } = await client.post('/trade/balance/set', null, {
    params: { amount: amount.toString() }
  });
  return data;
}

// ==================== 价格查询 API ====================

/**
 * 获取代币价格
 */
export async function getTokenPrice(tokenMint: string): Promise<{ 
  tokenMint: string; 
  price: number 
}> {
  const { data } = await client.get('/trade/price', {
    params: { tokenMint }
  });
  return data;
}

/**
 * 获取 SOL 的 USD 价格
 */
export async function getSolPriceInUsd(): Promise<{ currency: string; price: number }> {
  const { data } = await client.get('/trade/price/sol-usd');
  return data;
}

// ==================== 交易历史 API ====================

/**
 * 查询交易历史
 */
export async function getTradeHistory(
  tokenMint?: string,
  tradeType?: string,
  profitFilter: number = 0,
  limit: number = 50
): Promise<TradeRecord[]> {
  const params: Record<string, unknown> = { profitFilter, limit };
  if (tokenMint) {
    params.tokenMint = tokenMint;
  }
  if (tradeType && tradeType !== 'ALL') {
    params.tradeType = tradeType;
  }
  const { data } = await client.get<TradeRecord[]>('/trade/history', { params });
  return data;
}

/**
 * 清空交易历史（仅模拟盘）
 */
export async function clearTradeHistory(): Promise<{ success: boolean; error?: string }> {
  const { data } = await client.delete('/trade/history');
  return data;
}

