package com.pump.listener.chain;

import com.pump.listener.model.TokenEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 抽象过滤器基类
 * 提供通用的日志和错误处理功能
 */
public abstract class AbstractTokenFilter implements TokenFilter {
    
    protected final Logger logger = LoggerFactory.getLogger(getClass());
    
    @Override
    public boolean filter(TokenEvent event, FilterContext context) {
        String filterName = getName();
        logger.info("[FILTER] [{}] 开始过滤检查: {}", filterName, event.getMint());
        
        try {
            context.getExecutedFilters().add(filterName);
            boolean result = doFilter(event, context);
            
            if (result) {
                logger.info("[OK] [{}] 过滤通过", filterName);
            } else {
                logger.warn("[FAIL] [{}] 过滤未通过: {}", filterName, context.getRejectReason());
                context.reject(filterName, context.getRejectReason() != null ? 
                    context.getRejectReason() : getName() + " 检查未通过");
            }
            
            return result;
        } catch (Exception e) {
            logger.error("[FAIL] [{}] 过滤检查异常", filterName, e);
            context.addError(getName() + " 检查异常: " + e.getMessage());
            context.addRiskScore(10);
            context.reject(filterName, "检查异常: " + e.getMessage());
            return false;
        }
    }
    
    /**
     * 子类实现具体的过滤逻辑
     * 
     * @param event Token 事件
     * @param context 过滤上下文
     * @return true 表示通过，false 表示不通过
     */
    protected abstract boolean doFilter(TokenEvent event, FilterContext context);
    
    /**
     * 获取过滤器名称（用于日志）
     * 子类必须实现此方法
     */
    public abstract String getName();
    
    /**
     * 默认优先级为 100，子类可以覆盖
     */
    @Override
    public int getOrder() {
        return 100;
    }
}

