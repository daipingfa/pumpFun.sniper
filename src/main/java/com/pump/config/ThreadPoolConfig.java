package com.pump.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 线程池配置类
 * 隔离不同业务的线程资源，防止阻塞
 */
@Configuration
public class ThreadPoolConfig {
    
    /**
     * 1. 核心交易线程池（监听、决策、下单）- 响应最快，高优先级
     */
    @Bean("sniperExecutor")
    public Executor sniperExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        // 核心线程数 = CPU核心数
        executor.setCorePoolSize(Runtime.getRuntime().availableProcessors());
        // 最大线程数 = CPU核心数 * 2
        executor.setMaxPoolSize(Runtime.getRuntime().availableProcessors() * 2);
        // 队列容量，不宜过大，防止堆积
        executor.setQueueCapacity(1000);
        executor.setThreadNamePrefix("Sniper-Core-");
        // 拒绝策略：由调用者线程执行（降低速度但保证执行）
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.initialize();
        return executor;
    }

    /**
     * 2. 价格查询专用线程池（IO密集型）
     * 专门用于处理 HTTP 请求，允许更多线程，避免阻塞核心业务
     */
    @Bean("priceExecutor")
    public Executor priceExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(10); 
        executor.setMaxPoolSize(50); // 允许突发大量并发查询
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("Price-IO-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardOldestPolicy()); // 丢弃旧的任务（价格如果是旧的就没意义了）
        executor.initialize();
        return executor;
    }
    
    /**
     * 3. 数据库异步写入线程池
     * 用于非关键路径的日志记录、数据持久化
     */
    @Bean("dbExecutor")
    public Executor dbExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(2000);
        executor.setThreadNamePrefix("Async-DB-");
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.DiscardPolicy()); // 极端情况下丢弃日志，保命要紧
        executor.initialize();
        return executor;
    }
}

