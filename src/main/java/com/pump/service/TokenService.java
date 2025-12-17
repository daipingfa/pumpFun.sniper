package com.pump.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pump.entity.Token;
import com.pump.mapper.TokenMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 代币服务层
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class TokenService extends ServiceImpl<TokenMapper, Token> {
    
    private final TokenMapper tokenMapper;
    
    /**
     * 保存代币（如果已存在则更新）
     */
    public boolean saveOrUpdateToken(Token token) {
        // 检查是否已存在相同的 mint
        Token existingToken = tokenMapper.selectOne(
                new LambdaQueryWrapper<Token>()
                        .eq(Token::getMint, token.getMint())
                        .last("LIMIT 1")
        );
        
        if (existingToken != null) {
            // 更新现有记录
            token.setId(existingToken.getId());
            log.info("更新现有代币: mint={}", token.getMint());
            return tokenMapper.updateById(token) > 0;
        } else {
            // 插入新记录
            log.info("保存新代币: mint={}, name={}", token.getMint(), token.getName());
            return tokenMapper.insert(token) > 0;
        }
    }
    
    /**
     * 分页查询代币列表
     */
    public IPage<Token> listTokens(int current, int size, String keyword, String searchType) {
        Page<Token> page = new Page<>(current, size);
        LambdaQueryWrapper<Token> wrapper = new LambdaQueryWrapper<>();
        
        if (StringUtils.hasText(keyword)) {
            switch (searchType) {
                case "mint":
                    wrapper.like(Token::getMint, keyword);
                    break;
                case "name":
                    wrapper.like(Token::getName, keyword);
                    break;
                case "symbol":
                    wrapper.like(Token::getSymbol, keyword);
                    break;
                case "creator":
                    wrapper.like(Token::getCreator, keyword);
                    break;
                default:
                    // 默认搜索所有字段
                    wrapper.and(w -> w
                            .like(Token::getMint, keyword)
                            .or()
                            .like(Token::getName, keyword)
                            .or()
                            .like(Token::getSymbol, keyword)
                            .or()
                            .like(Token::getCreator, keyword)
                    );
            }
        }
        
        wrapper.orderByDesc(Token::getCreateTime);
        return tokenMapper.selectPage(page, wrapper);
    }
    
    /**
     * 搜索代币（支持多字段）
     */
    public List<Token> searchTokens(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return tokenMapper.selectList(new LambdaQueryWrapper<Token>().orderByDesc(Token::getCreateTime));
        }
        
        // 尝试精确匹配 mint
        Token exactMatch = tokenMapper.selectOne(
                new LambdaQueryWrapper<Token>()
                        .eq(Token::getMint, keyword)
                        .last("LIMIT 1")
        );
        
        if (exactMatch != null) {
            return List.of(exactMatch);
        }
        
        // 模糊搜索所有字段
        LambdaQueryWrapper<Token> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(w -> w
                .like(Token::getMint, keyword)
                .or()
                .like(Token::getName, keyword)
                .or()
                .like(Token::getSymbol, keyword)
                .or()
                .like(Token::getCreator, keyword)
        );
        wrapper.orderByDesc(Token::getCreateTime);
        return tokenMapper.selectList(wrapper);
    }
    
    /**
     * 根据 mint 查询
     */
    public Token getByMint(String mint) {
        return tokenMapper.selectOne(
                new LambdaQueryWrapper<Token>()
                        .eq(Token::getMint, mint)
                        .last("LIMIT 1")
        );
    }
    
    /**
     * 获取最近添加的代币
     */
    public List<Token> getRecentTokens(int limit) {
        Page<Token> page = new Page<>(1, limit);
        LambdaQueryWrapper<Token> wrapper = new LambdaQueryWrapper<>();
        wrapper.orderByDesc(Token::getCreateTime);
        IPage<Token> result = tokenMapper.selectPage(page, wrapper);
        return result.getRecords();
    }
}

