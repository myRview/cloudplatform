package com.cloudplatform.backend.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 接口文档配置（Knife4j / springdoc OpenAPI）。
 */
@Configuration
public class AgentKnife4jConfig {

	@Bean
	public OpenAPI openAPI() {
		Contact contact = new Contact()
				.name("CloudPlatform")
				.email("admin@cloudplatform.com");

		Info info = new Info()
				.title("CloudPlatform 智能助手服务接口文档")
				.description("智能助手 REST API 接口说明")
				.version("v1.0.0")
				.contact(contact);

		return new OpenAPI().info(info);
	}
}
