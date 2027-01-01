package com.cloudplatform.backend.config;

import dev.langchain4j.store.embedding.pgvector.PgVectorEmbeddingStore;
import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 向量存储专用数据源（PostgreSQL + pgvector），与业务主库 MySQL 完全隔离。
 */
@Data
@Configuration
@ConfigurationProperties(prefix = "pgsql")
public class PgVectorDataSourceConfig {

    private String host;
    private int port;
    private String database;
    private String username;
    private String password;
    private String table;
    private int dimension;

    @Bean
    public PgVectorEmbeddingStore PgSqlVectorEmbeddingStore() {
        return PgVectorEmbeddingStore.builder()
                .host(host)
                .port(port)
                .database(database)
                .user(username)
                .password(password)
                .table(table)
                .dimension(dimension)
                .build();
    }

}
