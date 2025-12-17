package com.pump.entity;

import com.baomidou.mybatisplus.annotation.*;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 模拟账户实体
 */
@Data
@TableName("mock_account")
public class MockAccount {

    @TableId(type = IdType.AUTO)
    private Long id;

    /**
     * 账户名称 (例如 "default")
     */
    private String accountName;

    /**
     * 余额 (SOL)
     */
    private BigDecimal balance;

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

