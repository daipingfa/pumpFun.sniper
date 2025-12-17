package com.pump.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.pump.entity.Token;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 代币 Mapper 接口
 */
@Mapper
public interface TokenMapper extends BaseMapper<Token> {
    
    /**
     * 根据名称模糊搜索
     */
    @Select("SELECT * FROM token WHERE deleted = 0 AND name LIKE CONCAT('%', #{keyword}, '%') ORDER BY create_time DESC")
    List<Token> searchByName(String keyword);
    
    /**
     * 根据合约地址精确或模糊搜索
     */
    @Select("SELECT * FROM token WHERE deleted = 0 AND (mint = #{keyword} OR mint LIKE CONCAT('%', #{keyword}, '%')) ORDER BY create_time DESC")
    List<Token> searchByMint(String keyword);
    
    /**
     * 根据符号搜索
     */
    @Select("SELECT * FROM token WHERE deleted = 0 AND symbol LIKE CONCAT('%', #{keyword}, '%') ORDER BY create_time DESC")
    List<Token> searchBySymbol(String keyword);
    
    /**
     * 根据创建者搜索
     */
    @Select("SELECT * FROM token WHERE deleted = 0 AND creator LIKE CONCAT('%', #{keyword}, '%') ORDER BY create_time DESC")
    List<Token> searchByCreator(String keyword);
}

