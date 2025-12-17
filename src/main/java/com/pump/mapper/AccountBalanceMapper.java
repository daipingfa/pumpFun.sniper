package com.pump.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pump.entity.AccountBalance;
import org.apache.ibatis.annotations.Mapper;

/**
 * 账户余额快照 Mapper
 */
@Mapper
public interface AccountBalanceMapper extends BaseMapper<AccountBalance> {
}

