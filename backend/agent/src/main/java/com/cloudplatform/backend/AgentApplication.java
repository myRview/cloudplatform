package com.cloudplatform.backend;

import com.cloudplatform.backend.config.CustomModelConfig;
import com.cloudplatform.backend.config.PgVectorDataSourceConfig;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@SpringBootApplication
@EnableDiscoveryClient
@EnableConfigurationProperties(value = {CustomModelConfig.class, PgVectorDataSourceConfig.class})
@MapperScan("com.cloudplatform.backend.mapper")
public class AgentApplication {

    public static void main(String[] args) {
        SpringApplication.run(AgentApplication.class, args);
    }

}
