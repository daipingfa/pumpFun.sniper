package com.pump.listener.chain;

import com.pump.listener.model.TokenEvent;

/**
 * Token 过滤器接口（责任链模式）
 * 如果某个过滤器返回 false，责任链将停止执行后续过滤器
 */
public interface TokenFilter {
    
    /**
     * 执行过滤检查
     * 
     * @param event Token 事件
     * @param context 过滤上下文，包含之前所有过滤器的结果
     * @return true 表示通过，继续下一个过滤器；false 表示不通过，停止责任链
     */
    boolean filter(TokenEvent event, FilterContext context);
    
    /**
     * 获取过滤器名称（用于日志）
     */
    String getName();
    
    /**
     * 获取过滤器优先级（数字越小优先级越高，先执行）
     */
    int getOrder();
}

