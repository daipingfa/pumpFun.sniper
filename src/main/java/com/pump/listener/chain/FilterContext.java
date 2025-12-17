package com.pump.listener.chain;

import com.pump.listener.model.TokenEvent;
import lombok.Data;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 过滤上下文
 * 用于在责任链中传递过滤结果和上下文信息
 */
@Data
public class FilterContext {
    
    /** Token 事件 */
    private final TokenEvent event;
    
    /** 基础分析结果（由 TokenAnalysisFilter 设置） */
    private Object analysisResult;
    
    /** 当前风险评分（累加） */
    private int riskScore = 0;
    
    /** 所有错误信息 */
    private List<String> errors = new ArrayList<>();
    
    /** 所有警告信息 */
    private List<String> warnings = new ArrayList<>();
    
    /** 已执行的过滤器名称列表 */
    private List<String> executedFilters = new ArrayList<>();
    
    /** 被拒绝的过滤器名称 */
    private String rejectedByFilter;
    
    /** 拒绝原因 */
    private String rejectReason;
    
    /** 自定义属性（用于存储各过滤器的特定结果） */
    private Map<String, Object> attributes = new HashMap<>();
    
    public FilterContext(TokenEvent event) {
        this.event = event;
    }
    
    /**
     * 添加错误信息
     */
    public void addError(String error) {
        this.errors.add(error);
    }
    
    /**
     * 添加警告信息
     */
    public void addWarning(String warning) {
        this.warnings.add(warning);
    }
    
    /**
     * 增加风险评分
     */
    public void addRiskScore(int score) {
        this.riskScore += score;
        if (this.riskScore > 100) {
            this.riskScore = 100;
        }
    }
    
    /**
     * 设置属性
     */
    public void setAttribute(String key, Object value) {
        this.attributes.put(key, value);
    }
    
    /**
     * 获取属性
     */
    @SuppressWarnings("unchecked")
    public <T> T getAttribute(String key) {
        return (T) this.attributes.get(key);
    }
    
    /**
     * 标记被某个过滤器拒绝
     */
    public void reject(String filterName, String reason) {
        this.rejectedByFilter = filterName;
        this.rejectReason = reason;
    }
    
    /**
     * 检查是否已被拒绝
     */
    public boolean isRejected() {
        return rejectedByFilter != null;
    }
    
    /**
     * 获取分析结果（兼容方法）
     */
    @SuppressWarnings("unchecked")
    public <T> T getAnalysisResult() {
        return (T) attributes.get("analysisResult");
    }
    
    /**
     * 设置分析结果（兼容方法）
     */
    public void setAnalysisResult(Object result) {
        attributes.put("analysisResult", result);
    }
}

