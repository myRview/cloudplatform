package com.cloudplatform.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 对话消息实体，对应表 c_chat_message。
 *
 * <p>一条记录 = 一个会话中的一条消息。messageJson 由 LangChain4j
 * ChatMessageSerializer 序列化，读取时由 ChatMessageDeserializer 还原。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("c_chat_message")
public class ChatMessageEntity extends BaseEntity {

    /** 会话ID，对应 ChatMemory.id() */
    private String sessionId;

    /** 消息序号，保证对话顺序 */
    private Integer messageIndex;

    /** 消息类型（USER/AI/SYSTEM/TOOL_EXECUTION_RESULT 等，冗余列） */
    private String messageType;

    /** 序列化后的消息 JSON */
    private String messageJson;
}
