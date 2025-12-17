import { reactive, computed } from 'vue';
import { getSolPriceInUsd } from './api';

export const globalState = reactive({
  currency: 'SOL' as 'SOL' | 'USD', // 当前显示的货币
  solPriceInUsd: 150.0, // SOL 对 USD 的汇率
});

// 切换货币
export function toggleCurrency() {
  globalState.currency = globalState.currency === 'SOL' ? 'USD' : 'SOL';
}

// 格式化价格显示
export function formatPrice(priceInSol: number | undefined | null, decimals = 9): string {
  // 处理可能的千分位字符串
  let val = priceInSol;
  if (typeof val === 'string') {
    val = (val as string).replace(/,/g, '');
  }
  
  const num = Number(val);
  if (priceInSol === undefined || priceInSol === null || isNaN(num)) {
    // console.warn('formatPrice invalid:', priceInSol);
    return '-';
  }
  
  if (globalState.currency === 'SOL') {
    return `${num.toFixed(decimals)} SOL`;
  } else {
    let rate = Number(globalState.solPriceInUsd);
    if (isNaN(rate) || rate <= 0) rate = 0; 
    
    const priceInUsd = num * rate;
    
    // 智能保留小数位
    let usdDecimals = 4;
    if (priceInUsd < 0.0001) usdDecimals = 8;
    else if (priceInUsd < 0.01) usdDecimals = 6;
    else if (priceInUsd < 1) usdDecimals = 4;
    else usdDecimals = 2;
    
    return `$${priceInUsd.toFixed(usdDecimals)}`;
  }
}

// 格式化总值/盈亏显示
export function formatValue(valueInSol: number | undefined | null): string {
  // 处理可能的千分位字符串
  let val = valueInSol;
  if (typeof val === 'string') {
    val = (val as string).replace(/,/g, '');
  }

  const num = Number(val);
  if (valueInSol === undefined || valueInSol === null || isNaN(num)) {
    // console.warn('formatValue invalid:', valueInSol, typeof valueInSol);
    return '-';
  }
  
  if (globalState.currency === 'SOL') {
    return `${num.toFixed(4)} SOL`;
  } else {
    let rate = Number(globalState.solPriceInUsd);
    if (isNaN(rate) || rate <= 0) rate = 0;

    const valueInUsd = num * rate;
    return `$${valueInUsd.toFixed(2)}`;
  }
}

// 初始化并定时刷新汇率
let intervalId: any = null;
export async function initCurrency() {
  await updateSolPrice();
  if (!intervalId) {
    intervalId = setInterval(updateSolPrice, 60000); // 1分钟更新一次
  }
}

async function updateSolPrice() {
  try {
    const response = await getSolPriceInUsd();
    // 兼容直接返回对象或Axios Response的情况
    const data: any = response;
    const price = Number(data.price || data.data?.price); // 尝试多种路径
    
    if (!isNaN(price) && price > 0) {
      globalState.solPriceInUsd = price;
      console.log('已更新 SOL 汇率:', price);
    } else {
        console.warn('获取到的 SOL 汇率无效:', data);
    }
  } catch (e) {
    console.warn('获取SOL汇率失败，使用缓存值', e);
  }
}

