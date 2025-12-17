package com.pump.config;

import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import okhttp3.ConnectionPool;
import okhttp3.Dispatcher;
import okhttp3.OkHttpClient;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * HTTP 客户端配置类，用于统一管理所有 HTTP 请求（包括 RPC 调用、第三方 API 等）。
 * <p>
 * 功能：
 * - 支持通过 application.yml 配置 HTTP 代理（用于需要代理访问外网的场景）。
 * - 提供统一的 HttpClient Bean，供所有服务注入使用。
 * - 后续所有需要发起 HTTP 请求的服务（Solana RPC、OKX API、其他链 RPC 等）都可以复用此配置。
 */
@Configuration
@ConfigurationProperties(prefix = "http")
@Data
@Slf4j
public class HttpClientConfig {

    /** HTTP 代理配置。 */
    private ProxyConfig proxy = new ProxyConfig();

    /**
     * 创建并返回配置了代理的 HttpClient Bean。
     * <p>
     * 如果 http.proxy.enabled=true，则使用配置的代理；否则使用直连。
     */
    @Bean
    public HttpClient httpClient() {
        HttpClient.Builder builder = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL);

        if (proxy.isEnabled() && proxy.getHost() != null && proxy.getPort() > 0) {
            InetSocketAddress proxyAddress = new InetSocketAddress(proxy.getHost(), proxy.getPort());
            ProxySelector proxySelector = ProxySelector.of(proxyAddress);
            builder.proxy(proxySelector);
            log.info("HTTP client configured with proxy: {}:{}", proxy.getHost(), proxy.getPort());
        } else {
            log.info("HTTP client configured without proxy (direct connection)");
        }

        return builder.build();
    }

    /**
     * 为 web3j 等基于 OkHttp 的客户端提供统一的 OkHttpClient，复用同一套代理配置。
     * 针对高并发场景进行了连接池优化。
     */
    @Bean
    public OkHttpClient web3jOkHttpClient() {
        // 连接池配置：保持 50 个空闲连接，5 分钟存活
        ConnectionPool connectionPool = new ConnectionPool(50, 5, TimeUnit.MINUTES);
        
        // 自定义 Dispatcher 以提高并发限制
        Dispatcher dispatcher = new Dispatcher(Executors.newFixedThreadPool(50));
        dispatcher.setMaxRequests(200);
        dispatcher.setMaxRequestsPerHost(50); // 关键：允许对同一 Host (如 DexScreener) 的高并发请求

        OkHttpClient.Builder builder = new OkHttpClient.Builder()
                .connectionPool(connectionPool)
                .connectTimeout(Duration.ofSeconds(10)) // 适度放宽连接超时
                .readTimeout(Duration.ofSeconds(10))    // 适度放宽读取超时
                .callTimeout(Duration.ofSeconds(20))
                .dispatcher(dispatcher);

        if (proxy.isEnabled() && proxy.getHost() != null && proxy.getPort() > 0) {
            InetSocketAddress addr = new InetSocketAddress(proxy.getHost(), proxy.getPort());
            builder.proxy(new Proxy(Proxy.Type.HTTP, addr));
            log.info("OkHttp client for web3j configured with proxy: {}:{}", proxy.getHost(), proxy.getPort());
        } else {
            log.info("OkHttp client for web3j configured without proxy (direct connection)");
        }

        return builder.build();
    }

    /**
     * HTTP 代理配置内部类。
     */
    @Data
    public static class ProxyConfig {
        /** 是否启用代理。 */
        private boolean enabled = false;

        /** 代理服务器地址（例如 127.0.0.1）。 */
        private String host;

        /** 代理服务器端口（例如 10809）。 */
        private int port;
        
        // Lombok @Data 应该生成这些方法，但为了确保编译通过，手动添加
        public boolean isEnabled() {
            return enabled;
        }
        
        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
        
        public String getHost() {
            return host;
        }
        
        public void setHost(String host) {
            this.host = host;
        }
        
        public int getPort() {
            return port;
        }
        
        public void setPort(int port) {
            this.port = port;
        }
    }
}
