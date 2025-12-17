package com.pump.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * OpenAPI 3.0 配置（使用 springdoc-openapi 替代 Springfox）
 */
@Configuration
public class OpenApiConfig {
    
    @Bean
    public OpenAPI customOpenAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Pump.fun Sniper Platform API")
                        .description("Real-time pump.fun sniper platform with risk filtering and analysis")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("Pump.fun Sniper")
                                .email("")));
    }
}

