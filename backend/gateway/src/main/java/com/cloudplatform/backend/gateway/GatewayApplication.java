package com.cloudplatform.backend.gateway;

import com.cloudplatform.backend.gateway.config.GatewayRequestProperties;
import com.cloudplatform.backend.gateway.config.GatewayWhitelistProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;

@EnableDiscoveryClient
@SpringBootApplication
@EnableConfigurationProperties({GatewayWhitelistProperties.class, GatewayRequestProperties.class})
public class GatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(GatewayApplication.class, args);
    }
}
