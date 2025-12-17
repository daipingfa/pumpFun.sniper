package com.pump.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 测试批次/会话
 * 用于记录一段连续测试的上下文和策略配置
 */
@Data
@TableName("test_session")
public class TestSession {
    @TableId(type = IdType.AUTO)
    private Long id;

    private String name; // 批次名称 (e.g., "策略A-高频测试")
    
    private String strategyConfigJson; // 策略配置快照 (JSON)
    
    private LocalDateTime createTime;
    
    private LocalDateTime endTime; // 结束时间
    
    private Boolean isActive; // 是否为当前激活的批次

    private BigDecimal initialTotalAssets; // 初始总资产 (SOL)
    private BigDecimal finalTotalAssets;   // 结束时总资产 (SOL)
}

