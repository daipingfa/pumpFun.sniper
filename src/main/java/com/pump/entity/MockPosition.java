package com.pump.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 模拟持仓实体
 */
@Data
@TableName("mock_position")
public class MockPosition {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 代币合约地址
     */
    private String tokenMint;

    /**
     * 代币符号
     */
    private String tokenSymbol;

    /**
     * 持仓数量
     */
    private BigDecimal amount;

    /**
     * 平均成本价
     */
    private BigDecimal avgPrice;

    /**
     * 总成本
     */
    private BigDecimal totalCost;

    /**
     * 创建时间
     */
    @TableField(fill = FieldFill.INSERT)
    private LocalDateTime createTime;

    /**
     * 更新时间
     */
    @TableField(fill = FieldFill.INSERT_UPDATE)
    private LocalDateTime updateTime;

    /**
     * 逻辑删除
     */
    @TableLogic
    private Integer deleted;
}

