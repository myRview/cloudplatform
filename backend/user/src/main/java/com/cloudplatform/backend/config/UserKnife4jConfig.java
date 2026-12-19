package com.cloudplatform.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;

/**
 * 接口文档配置（Knife4j / springdoc OpenAPI）。
 */
@Configuration
public class UserKnife4jConfig {

	@Bean
	public OpenAPI openAPI() {
		Contact contact = new Contact()
				.name("CloudPlatform")
				.email("admin@cloudplatform.com");

		Info info = new Info()
				.title("CloudPlatform 用户服务接口文档")
				.description("用户模块 REST API 接口说明")
				.version("v1.0.0")
				.contact(contact);

		return new OpenAPI().info(info);
	}
}
