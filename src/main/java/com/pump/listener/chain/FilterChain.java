package com.pump.listener.chain;

import com.pump.listener.model.TokenEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 过滤器责任链
 * 按优先级顺序执行过滤器，如果某个过滤器返回 false，则停止执行
 */
@Component
public class FilterChain {
    
    private static final Logger logger = LoggerFactory.getLogger(FilterChain.class);

    @Autowired
    private List<TokenFilter> filters;

    /**
     * 执行过滤责任链
     * 
     * @param event Token 事件
     * @return FilterContext 包含所有过滤结果
     */
    public FilterContext execute(TokenEvent event) {
        FilterContext context = new FilterContext(event);
        logger.info("[CHAIN] 开始执行过滤责任链，共 {} 个过滤器", filters.size());
        List<TokenFilter> list = filters.stream()
                .sorted(Comparator.comparingInt(TokenFilter::getOrder)).toList();

        for (int i = 0; i < list.size(); i++) {
            TokenFilter filter = list.get(i);
            logger.warn("==============="+(i+1)+":执行【"+filter.getName()+"】"+"===============");
            // 如果已经被拒绝，停止执行
            if (context.isRejected()) {
                logger.info("[STOP] 责任链已停止，被 {} 拒绝", context.getRejectedByFilter());
                break;
            }
            // 执行过滤器
            boolean passed = filter.filter(event, context);
            if (!passed) {
                // 过滤器未通过，停止责任链
                logger.warn("校验停止：由于{} 未通过", filter.getName());
                break;
            }
        }
        // 记录最终结果
        if (context.isRejected()) {
            logger.warn("❌❌❌❌❌❌❌过滤责任链执行完成，Token 被拒绝❌❌❌❌❌❌❌");
            logger.warn("   拒绝原因: {}", context.getRejectReason());
            logger.warn("   风险评分: {}/100", context.getRiskScore());
        } else {
            logger.info("✅✅✅✅✅✅✅ 过滤责任链执行完成，Token 通过所有检查✅✅✅✅✅✅✅");
            logger.info("   风险评分: {}/100", context.getRiskScore());
            logger.info("   已执行过滤器: {}", String.join(" -> ", context.getExecutedFilters()));
        }
        
        return context;
    }
    
    /**
     * 清空所有过滤器
     */
    public void clear() {
        filters.clear();
    }
    
    /**
     * 获取过滤器数量
     */
    public int size() {
        return filters.size();
    }
}

