package com.pump.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pump.entity.MockPosition;
import org.apache.ibatis.annotations.Mapper;

/**
 * 模拟持仓 Mapper
 */
@Mapper
public interface MockPositionMapper extends BaseMapper<MockPosition> {
}

