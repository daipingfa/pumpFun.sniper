/**
 * 代币相关 API
 */
import client, { PageResult } from './client';

// 实时代币结果类型
export interface TokenResult {
  mint: string;
  name: string;
  symbol: string;
  creator: string;
  timestamp: number;
  baseRiskScore: number;
  onChainRiskScore?: number;
  offChainRiskScore?: number;
  strategyRiskScore?: number;
  finalRiskScore: number;
  initialLiquidity: number;
  sellRestricted: boolean;
  transferFeeDetected: boolean;
  warnings: string[];
  errors: string[];
  detectedAt: string;
}

// 数据库中的代币类型
export interface Token {
  id?: number;
  mint: string;
  name?: string;
  symbol?: string;
  creator?: string;
  signature?: string;
  decimals?: number;
  totalSupply?: number;
  tokenTimestamp?: number;
  initialBuy?: number;
  solAmount?: number;
  bondingCurveKey?: string;
  vTokensInBondingCurve?: number;
  vSolInBondingCurve?: number;
  marketCapSol?: number;
  uri?: string;
  isMayhemMode?: boolean;
  pool?: string;
  baseRiskScore?: number;
  onChainRiskScore?: number;
  offChainRiskScore?: number;
  strategyRiskScore?: number;
  finalRiskScore: number;
  initialLiquidity?: number;
  sellRestricted?: boolean;
  transferFeeDetected?: boolean;
  transferFeePercent?: number;
  creatorTokensCreated?: number;
  creatorRugCount?: number;
  socialCheckPassed?: boolean;
  hasTwitter?: boolean;
  hasTelegram?: boolean;
  hasDiscord?: boolean;
  hasWebsite?: boolean;
  holderDistributionPassed?: boolean;
  holderTop1Percent?: number;
  holderTop10Percent?: number;
  warnings?: string;
  errors?: string;
  detectedAt?: string;
  createTime?: string;
  updateTime?: string;
}

// 所有新币类型
export interface AllToken {
  id?: number;
  mint: string;
  name?: string;
  symbol?: string;
  creator?: string;
  signature?: string;
  txType?: string;
  traderPublicKey?: string;
  decimals?: number;
  initialBuy?: number;
  solAmount?: number;
  bondingCurveKey?: string;
  vTokensInBondingCurve?: number;
  vSolInBondingCurve?: number;
  marketCapSol?: number;
  buyingPower?: number;
  curveStatus?: string;
  uri?: string;
  isMayhemMode?: boolean;
  pool?: string;
  tokenTimestamp?: number;
  passedFilter?: boolean;
  filterRiskScore?: number;
  filterRejectReason?: string;
  createTime?: string;
  updateTime?: string;
}

// 所有新币统计
export interface AllTokenStatistics {
  total: number;
  passed: number;
  failed: number;
}

// 过滤状态
export interface FilterStatus {
  enabled: boolean;
}

// ==================== 实时代币 API ====================

/**
 * 获取实时代币列表（内存缓存）
 */
export async function fetchTokens(): Promise<TokenResult[]> {
  const { data } = await client.get<TokenResult[]>('/tokens');
  return data;
}

/**
 * 清空实时代币列表
 */
export async function clearTokens(): Promise<void> {
  await client.delete('/tokens');
}

// ==================== 数据库代币 API ====================

/**
 * 分页查询代币列表
 */
export async function fetchTokensPage(
  current: number = 1,
  size: number = 10,
  keyword?: string,
  searchType: string = 'all'
): Promise<PageResult<Token>> {
  const params: Record<string, unknown> = { current, size, searchType };
  if (keyword) {
    params.keyword = keyword;
  }
  const { data } = await client.get<PageResult<Token>>('/tokens/page', { params });
  return data;
}

/**
 * 搜索代币
 */
export async function searchTokens(keyword: string): Promise<Token[]> {
  const { data } = await client.get<Token[]>('/tokens/search', {
    params: { keyword }
  });
  return data;
}

/**
 * 根据合约地址获取代币详情
 */
export async function getTokenByMint(mint: string): Promise<Token> {
  const { data } = await client.get<Token>(`/tokens/${mint}`);
  return data;
}

/**
 * 获取最近添加的代币
 */
export async function getRecentTokens(limit: number = 20): Promise<Token[]> {
  const { data } = await client.get<Token[]>('/tokens/recent', {
    params: { limit }
  });
  return data;
}

// ==================== 所有新币 API ====================

/**
 * 分页查询所有新币
 */
export async function fetchAllTokensPage(
  current: number = 1,
  size: number = 10,
  keyword?: string,
  searchType: string = 'all',
  passedFilter?: boolean
): Promise<PageResult<AllToken>> {
  const params: Record<string, unknown> = { current, size, searchType };
  if (keyword) {
    params.keyword = keyword;
  }
  if (passedFilter !== undefined) {
    params.passedFilter = passedFilter;
  }
  const { data } = await client.get<PageResult<AllToken>>('/all-tokens/page', { params });
  return data;
}

/**
 * 搜索所有新币
 */
export async function searchAllTokens(keyword: string): Promise<AllToken[]> {
  const { data } = await client.get<AllToken[]>('/all-tokens/search', {
    params: { keyword }
  });
  return data;
}

/**
 * 根据合约地址获取新币详情
 */
export async function getAllTokenByMint(mint: string): Promise<AllToken> {
  const { data } = await client.get<AllToken>(`/all-tokens/${mint}`);
  return data;
}

/**
 * 获取最近的所有新币
 */
export async function getRecentAllTokens(limit: number = 20): Promise<AllToken[]> {
  const { data } = await client.get<AllToken[]>('/all-tokens/recent', {
    params: { limit }
  });
  return data;
}

/**
 * 获取所有新币统计信息
 */
export async function getAllTokenStatistics(): Promise<AllTokenStatistics> {
  const { data } = await client.get<AllTokenStatistics>('/all-tokens/statistics');
  return data;
}

// ==================== 过滤器 API ====================

/**
 * 获取过滤状态
 */
export async function getFilterStatus(): Promise<FilterStatus> {
  const { data } = await client.get<FilterStatus>('/filter/status');
  return data;
}

/**
 * 设置过滤状态
 */
export async function setFilterEnabled(enabled: boolean): Promise<FilterStatus> {
  const { data } = await client.post<FilterStatus>('/filter/enable', null, {
    params: { enabled }
  });
  return data;
}

