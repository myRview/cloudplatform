package com.cloudplatform.backend.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
@Data
@ConfigurationProperties(prefix = "aliyun")
public class CustomModelConfig {

    private String apiKey;

    private String apiUrl;

    private String imageSDKUrl;

    private boolean requestLog = true;

    private boolean responseLog = true;


}
