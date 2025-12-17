package com.pump;

import com.pump.config.SniperProperties;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(SniperProperties.class)
@MapperScan("com.pump.mapper")
@EnableScheduling
public class PumpFunApplication {
    public static void main(String[] args) {
        SpringApplication.run(PumpFunApplication.class, args);
    }
}

