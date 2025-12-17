package com.pump.util;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pump.trade.config.TradeConfig;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import okhttp3.*;
import org.springframework.stereotype.Component;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;

@Slf4j
@Component
@RequiredArgsConstructor
public class OkxApiClient {

    private final OkHttpClient okHttpClient;
    private final ObjectMapper objectMapper;
    private final TradeConfig tradeConfig;

    private static final DateTimeFormatter ISO_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'")
            .withZone(ZoneOffset.UTC);

    /**
     * 发送 POST 请求
     * @param requestPath 请求路径 (例如 /api/v6/dex/market/price)
     * @param body JSON 请求体
     * @return 响应的 JsonNode
     */
    public JsonNode post(String requestPath, String body) {
        return executeRequest("POST", requestPath, body);
    }

    /**
     * 发送 GET 请求
     * @param requestPath 请求路径
     * @return 响应的 JsonNode
     */
    public JsonNode get(String requestPath) {
        return executeRequest("GET", requestPath, "");
    }

    private JsonNode executeRequest(String method, String requestPath, String body) {
        TradeConfig.OkxConfig config = tradeConfig.getOkx();
        if (config.getApiKey() == null || config.getSecretKey() == null || config.getPassphrase() == null) {
            log.warn("OKX API 配置缺失，无法发送请求");
            return null;
        }

        String timestamp = ISO_FMT.format(Instant.now());
        String baseUrl = config.getBaseUrl();
        if (baseUrl == null || baseUrl.isEmpty()) {
            baseUrl = "https://web3.okx.com";
        }
        String url = baseUrl + requestPath;

        try {
            String sign = generateSignature(timestamp, method, requestPath, body, config.getSecretKey());

            Request.Builder builder = new Request.Builder()
                    .url(url)
                    .header("Content-Type", "application/json")
                    .header("OK-ACCESS-KEY", config.getApiKey())
                    .header("OK-ACCESS-SIGN", sign)
                    .header("OK-ACCESS-PASSPHRASE", config.getPassphrase())
                    .header("OK-ACCESS-TIMESTAMP", timestamp);

            if ("POST".equalsIgnoreCase(method)) {
                builder.post(RequestBody.create(body, MediaType.parse("application/json")));
            } else {
                builder.get();
            }

            try (Response response = okHttpClient.newCall(builder.build()).execute()) {
                if (!response.isSuccessful() || response.body() == null) {
                    log.warn("OKX 请求失败: {} {}, code={}, body={}", method, requestPath, response.code(), 
                        response.body() != null ? response.body().string() : "null");
                    return null;
                }
                String respBody = response.body().string();
                return objectMapper.readTree(respBody);
            }
        } catch (Exception e) {
            log.error("OKX 请求异常: {}", e.getMessage());
            return null;
        }
    }

    private String generateSignature(String timestamp, String method, String requestPath, String body, String secretKey) throws Exception {
        String preHash = timestamp + method + requestPath + body;
        Mac hmacSha256 = Mac.getInstance("HmacSHA256");
        SecretKeySpec secKey = new SecretKeySpec(secretKey.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        hmacSha256.init(secKey);
        byte[] hash = hmacSha256.doFinal(preHash.getBytes(StandardCharsets.UTF_8));
        return Base64.getEncoder().encodeToString(hash);
    }
}

