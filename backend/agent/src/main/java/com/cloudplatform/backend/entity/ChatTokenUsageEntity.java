package com.cloudplatform.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 每次问答的 token 消耗记录，对应表 c_chat_token_usage。
 *
 * <p>token 字段允许为 NULL：部分模型在流式响应中未返回 usage，
 * 统计时 SUM 会自动忽略 NULL，避免把「未知」误记为「0」。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("c_chat_token_usage")
public class ChatTokenUsageEntity extends BaseEntity {

    /** 会话ID */
    private String sessionId;

    /** 所属用户ID */
    private Integer userId;

    /** 模型名称 */
    private String modelName;

    /** 输入 token 数 */
    private Integer inputTokens;

    /** 输出 token 数 */
    private Integer outputTokens;

    /** 总 token 数 */
    private Integer totalTokens;

    /** 本轮问答耗时（毫秒） */
    private Integer latencyMs;
}
