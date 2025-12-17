package com.pump.trade;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.pump.entity.MockAccount;
import com.pump.mapper.MockAccountMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.annotation.PostConstruct;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 资金管理服务 (支持持久化)
 */
@Slf4j
@Service
public class BalanceService {
    
    private final com.pump.trade.config.TradeConfig tradeConfig;
    private final MockAccountMapper mockAccountMapper;
    
    public BalanceService(com.pump.trade.config.TradeConfig tradeConfig, MockAccountMapper mockAccountMapper) {
        this.tradeConfig = tradeConfig;
        this.mockAccountMapper = mockAccountMapper;
    }
    
    // 内存中的余额缓存，减少数据库查询
    private volatile BigDecimal balance;
    
    // 余额锁
    private final ReentrantLock balanceLock = new ReentrantLock();
    
    // 默认账户名
    private static final String DEFAULT_ACCOUNT_NAME = "default";
    
    /**
     * 初始化余额
     */
    @PostConstruct
    public void initialize() {
        balanceLock.lock();
        try {
            // 1. 尝试从数据库获取
            LambdaQueryWrapper<MockAccount> query = new LambdaQueryWrapper<>();
            query.eq(MockAccount::getAccountName, DEFAULT_ACCOUNT_NAME);
            MockAccount account = mockAccountMapper.selectOne(query);
            
            if (account != null) {
                balance = account.getBalance();
                log.info("从数据库加载模拟资金: {} SOL", balance);
            } else {
                // 2. 如果没有，使用配置的初始余额并保存到数据库
                String balanceStr = tradeConfig.getMock().getInitialBalance();
                balance = new BigDecimal(balanceStr);
                
                MockAccount newAccount = new MockAccount();
                newAccount.setAccountName(DEFAULT_ACCOUNT_NAME);
                newAccount.setBalance(balance);
                mockAccountMapper.insert(newAccount);
                
                log.info("初始化模拟资金并保存到数据库: {} SOL", balance);
            }
        } catch (Exception e) {
            log.error("初始化资金失败", e);
            // 降级：仅使用内存
            String balanceStr = tradeConfig.getMock().getInitialBalance();
            balance = new BigDecimal(balanceStr);
        } finally {
            balanceLock.unlock();
        }
    }
    
    private BigDecimal getInitialBalance() {
        String balanceStr = tradeConfig.getMock().getInitialBalance();
        return new BigDecimal(balanceStr);
    }
    
    /**
     * 获取当前余额
     */
    public CompletableFuture<BigDecimal> getBalance() {
        return CompletableFuture.supplyAsync(() -> {
            if (balance == null) {
                initialize();
            }
            return balance.setScale(9, RoundingMode.DOWN);
        });
    }
    
    /**
     * 扣除余额 (优化：锁内只操作内存，释放锁后异步更新数据库)
     */
    public CompletableFuture<Boolean> deductBalance(BigDecimal amount) {
        return CompletableFuture.supplyAsync(() -> {
            boolean success = false;
            BigDecimal newBalance = null;
            
            balanceLock.lock();
            try {
                if (balance.compareTo(amount) >= 0) {
                    balance = balance.subtract(amount);
                    balance = balance.setScale(9, RoundingMode.DOWN);
                    newBalance = balance;
                    success = true;
                }
            } finally {
                balanceLock.unlock();
            }
            
            if (success) {
                // 释放锁后，异步更新数据库
                final BigDecimal finalBalance = newBalance;
                CompletableFuture.runAsync(() -> updateDatabaseBalance(finalBalance));
                log.debug("扣除余额: {} SOL, 剩余: {} SOL", amount, finalBalance);
                return true;
            } else {
                log.warn("余额不足: 当前 {} SOL, 需要 {} SOL", balance, amount);
                return false;
            }
        });
    }
    
    /**
     * 增加余额 (优化：锁内只操作内存，释放锁后异步更新数据库)
     */
    public CompletableFuture<Void> addBalance(BigDecimal amount) {
        return CompletableFuture.runAsync(() -> {
            BigDecimal newBalance;
            balanceLock.lock();
            try {
                balance = balance.add(amount);
                balance = balance.setScale(9, RoundingMode.DOWN);
                newBalance = balance;
            } finally {
                balanceLock.unlock();
            }
            
            // 释放锁后，异步更新数据库
            updateDatabaseBalance(newBalance);
            log.debug("增加余额: {} SOL, 当前: {} SOL", amount, newBalance);
        });
    }
    
    /**
     * 更新数据库中的余额
     */
    private void updateDatabaseBalance(BigDecimal newBalance) {
        LambdaQueryWrapper<MockAccount> query = new LambdaQueryWrapper<>();
        query.eq(MockAccount::getAccountName, DEFAULT_ACCOUNT_NAME);
        
        MockAccount account = new MockAccount();
        account.setBalance(newBalance);
        
        mockAccountMapper.update(account, query);
    }
    
    /**
     * 重置余额为初始值
     */
    public void resetBalance() {
        balanceLock.lock();
        try {
            balance = getInitialBalance();
            updateDatabaseBalance(balance);
            log.info("重置余额: {} SOL", balance);
        } finally {
            balanceLock.unlock();
        }
    }
    
    /**
     * 设置余额（用于测试）
     */
    public void setBalance(BigDecimal newBalance) {
        balanceLock.lock();
        try {
            balance = newBalance.setScale(9, RoundingMode.DOWN);
            updateDatabaseBalance(balance);
            log.info("设置余额: {} SOL", balance);
        } finally {
            balanceLock.unlock();
        }
    }
}

