package com.pump.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.pump.entity.TestSession;
import com.pump.entity.TradeOrder;
import com.pump.mapper.TestSessionMapper;
import com.pump.mapper.TradeOrderMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 旧数据迁移工具
 * 启动时自动将没有 batch_id 的历史订单归档到一个默认批次中
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class LegacyDataMigration implements CommandLineRunner {

    private final TestSessionMapper sessionMapper;
    private final TradeOrderMapper tradeOrderMapper;

    @Override
    @Transactional
    public void run(String... args) throws Exception {
        // 1. 检查是否存在未关联批次的数据 (batch_id is NULL)
        Long count = tradeOrderMapper.selectCount(new LambdaQueryWrapper<TradeOrder>()
                .isNull(TradeOrder::getBatchId));

        if (count > 0) {
            log.info("🔍 发现 {} 条历史交易数据未关联批次，准备进行归档迁移...", count);

            // 2. 查找或创建 "历史数据归档" 批次
            String legacyBatchName = "历史数据归档";
            TestSession legacySession = sessionMapper.selectOne(new LambdaQueryWrapper<TestSession>()
                    .eq(TestSession::getName, legacyBatchName)
                    .last("LIMIT 1"));

            if (legacySession == null) {
                legacySession = new TestSession();
                legacySession.setName(legacyBatchName);
                // 设置一个较早的时间，避免干扰新数据排序
                legacySession.setCreateTime(LocalDateTime.now().minusMonths(1)); 
                legacySession.setEndTime(LocalDateTime.now());
                legacySession.setStrategyConfigJson("{\"note\": \"Legacy Data Auto-Migration\"}");
                legacySession.setIsActive(false);
                sessionMapper.insert(legacySession);
                log.info("➕ 已创建归档批次: {} (ID: {})", legacyBatchName, legacySession.getId());
            }

            // 3. 批量更新旧数据
            int updated = tradeOrderMapper.update(null, new LambdaUpdateWrapper<TradeOrder>()
                    .isNull(TradeOrder::getBatchId)
                    .set(TradeOrder::getBatchId, legacySession.getId()));

            log.info("✅ 历史数据迁移完成！共归档 {} 条交易记录到 '{}'。", updated, legacyBatchName);
        } else {
            log.debug("✨ 没有发现需要迁移的历史数据。");
        }
    }
}

