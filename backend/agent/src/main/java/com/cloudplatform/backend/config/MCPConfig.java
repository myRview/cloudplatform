package com.cloudplatform.backend.config;

import dev.langchain4j.mcp.McpToolProvider;
import dev.langchain4j.mcp.client.DefaultMcpClient;
import dev.langchain4j.mcp.client.McpClient;
import dev.langchain4j.mcp.client.transport.McpTransport;
import dev.langchain4j.mcp.client.transport.http.StreamableHttpMcpTransport;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;

import java.util.Map;

//@Configuration
public class MCPConfig {

    @Value("${bigmodel.apiKey}")
    private String apiKey;

    private static final String URL = "https://open.bigmodel.cn/api/mcp/web_search_prime/mcp";

    @Bean
    public McpToolProvider mcpToolProvider() {
        McpTransport transport = new StreamableHttpMcpTransport.Builder()
                .url(URL)
                .customHeaders(Map.of("Authorization", "Bearer " + apiKey))
                .build();

        McpClient mcpClient = new DefaultMcpClient.Builder()
                .transport(transport)
                .protocolVersion("2025-11-25") // 跳过 server/discover 探测，规避 500
                .build();

        return McpToolProvider.builder()
                .mcpClients(mcpClient)
                .build();
    }
}
