package com.pump.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pump.entity.MockAccount;
import org.apache.ibatis.annotations.Mapper;

/**
 * 模拟账户 Mapper
 */
@Mapper
public interface MockAccountMapper extends BaseMapper<MockAccount> {
}

