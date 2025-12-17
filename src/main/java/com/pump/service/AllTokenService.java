package com.pump.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.baomidou.mybatisplus.extension.service.impl.ServiceImpl;
import com.pump.entity.AllToken;
import com.pump.mapper.AllTokenMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 所有新币服务层
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AllTokenService extends ServiceImpl<AllTokenMapper, AllToken> {
    
    private final AllTokenMapper allTokenMapper;
    
    /**
     * 保存或更新新币（如果已存在则更新）
     */
    public boolean saveOrUpdateToken(AllToken token) {
        // 检查是否已存在相同的 mint
        AllToken existingToken = allTokenMapper.selectOne(
                new LambdaQueryWrapper<AllToken>()
                        .eq(AllToken::getMint, token.getMint())
                        .last("LIMIT 1")
        );
        
        if (existingToken != null) {
            // 更新现有记录
            token.setId(existingToken.getId());
            log.debug("更新现有新币记录: mint={}", token.getMint());
            return allTokenMapper.updateById(token) > 0;
        } else {
            // 插入新记录
            log.info("保存新币记录: mint={}, name={}", token.getMint(), token.getName());
            return allTokenMapper.insert(token) > 0;
        }
    }
    
    /**
     * 分页查询所有新币列表
     */
    public IPage<AllToken> listAllTokens(int current, int size, String keyword, String searchType, Boolean passedFilter) {
        Page<AllToken> page = new Page<>(current, size);
        LambdaQueryWrapper<AllToken> wrapper = new LambdaQueryWrapper<>();
        
        // 搜索条件
        if (StringUtils.hasText(keyword)) {
            switch (searchType) {
                case "mint":
                    wrapper.like(AllToken::getMint, keyword);
                    break;
                case "name":
                    wrapper.like(AllToken::getName, keyword);
                    break;
                case "symbol":
                    wrapper.like(AllToken::getSymbol, keyword);
                    break;
                case "creator":
                    wrapper.like(AllToken::getCreator, keyword);
                    break;
                default:
                    // 默认搜索所有字段
                    wrapper.and(w -> w
                            .like(AllToken::getMint, keyword)
                            .or()
                            .like(AllToken::getName, keyword)
                            .or()
                            .like(AllToken::getSymbol, keyword)
                            .or()
                            .like(AllToken::getCreator, keyword)
                    );
            }
        }
        
        // 筛选条件（是否通过筛选）
        if (passedFilter != null) {
            wrapper.eq(AllToken::getPassedFilter, passedFilter);
        }
        
        wrapper.orderByDesc(AllToken::getCreateTime);
        return allTokenMapper.selectPage(page, wrapper);
    }
    
    /**
     * 搜索所有新币（支持多字段）
     */
    public List<AllToken> searchAllTokens(String keyword) {
        if (!StringUtils.hasText(keyword)) {
            return allTokenMapper.selectList(
                    new LambdaQueryWrapper<AllToken>().orderByDesc(AllToken::getCreateTime)
            );
        }
        
        // 尝试精确匹配 mint
        AllToken exactMatch = allTokenMapper.selectOne(
                new LambdaQueryWrapper<AllToken>()
                        .eq(AllToken::getMint, keyword)
                        .last("LIMIT 1")
        );
        
        if (exactMatch != null) {
            return List.of(exactMatch);
        }
        
        // 模糊搜索所有字段
        LambdaQueryWrapper<AllToken> wrapper = new LambdaQueryWrapper<>();
        wrapper.and(w -> w
                .like(AllToken::getMint, keyword)
                .or()
                .like(AllToken::getName, keyword)
                .or()
                .like(AllToken::getSymbol, keyword)
                .or()
                .like(AllToken::getCreator, keyword)
        );
        wrapper.orderByDesc(AllToken::getCreateTime);
        return allTokenMapper.selectList(wrapper);
    }
    
    /**
     * 根据 mint 查询
     */
    public AllToken getByMint(String mint) {
        return allTokenMapper.selectOne(
                new LambdaQueryWrapper<AllToken>()
                        .eq(AllToken::getMint, mint)
                        .last("LIMIT 1")
        );
    }
    
    /**
     * 获取最近添加的新币
     */
    public List<AllToken> getRecentTokens(int limit) {
        Page<AllToken> page = new Page<>(1, limit);
        LambdaQueryWrapper<AllToken> wrapper = new LambdaQueryWrapper<>();
        wrapper.orderByDesc(AllToken::getCreateTime);
        IPage<AllToken> result = allTokenMapper.selectPage(page, wrapper);
        return result.getRecords();
    }
    
    /**
     * 统计通过筛选的新币数量
     */
    public long countPassedTokens() {
        return allTokenMapper.selectCount(
                new LambdaQueryWrapper<AllToken>()
                        .eq(AllToken::getPassedFilter, true)
        );
    }
    
    /**
     * 统计未通过筛选的新币数量
     */
    public long countFailedTokens() {
        return allTokenMapper.selectCount(
                new LambdaQueryWrapper<AllToken>()
                        .eq(AllToken::getPassedFilter, false)
        );
    }
}

