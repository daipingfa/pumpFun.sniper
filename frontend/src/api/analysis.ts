import axios from 'axios';

const request = axios.create({
  baseURL: '/api'
});

export interface TestSession {
  id: number;
  name: string;
  strategyConfigJson: string;
  createTime: string;
  endTime?: string;
  isActive: boolean;
}

export interface BatchAnalysisResult {
  batchId: number;
  batchName: string;
  startTime: string;
  strategyConfig: string; // JSON string
  totalOrders: number;
  buyCount: number;
  sellCount: number;
  totalPnL: number;
  totalFee: number;
  winRate: number;
  maxProfit: number;
  maxLoss: number;
  avgHoldingSeconds?: number;
  maxHoldingSeconds?: number;
  minHoldingSeconds?: number;
  tradeHistory: TradeOrderSummary[];
  assetSnapshotHistory?: AssetSnapshot[];
  initialTotalAssets?: number;
}

export interface AssetSnapshot {
  timestamp: string;
  totalAssets: number;
}

export interface TradeOrderSummary {
  tokenMint: string;
  tradeType: string;
  profit?: number;
  timestamp: string;
  holdingSeconds?: number;
}

export async function getSessions(): Promise<TestSession[]> {
  const { data } = await request.get<TestSession[]>('/analysis/sessions');
  return data;
}

export async function startNewSession(name?: string): Promise<TestSession> {
  const { data } = await request.post<TestSession>('/analysis/sessions/new', null, { params: { name } });
  return data;
}

export async function getBatchStats(batchId: number): Promise<BatchAnalysisResult> {
  const { data } = await request.get<BatchAnalysisResult>(`/analysis/stats/${batchId}`);
  return data;
}

export async function getCurrentBatchId(): Promise<number> {
  const { data } = await request.get<number>('/analysis/current');
  return data;
}

