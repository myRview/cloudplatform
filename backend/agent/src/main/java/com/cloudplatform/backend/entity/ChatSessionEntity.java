package com.cloudplatform.backend.entity;

import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 对话会话实体，对应表 c_chat_session。
 *
 * <p>一条记录 = 用户的一条对话（对话列表中的一项）。
 * 通过 sessionId 与 c_chat_message 关联，userId 关联所属用户。
 */
@Data
@EqualsAndHashCode(callSuper = true)
@TableName("c_chat_session")
public class ChatSessionEntity extends BaseEntity {

    /** 会话ID，对应 ChatMemory.id() */
    private String sessionId;

    /** 所属用户ID */
    private Integer userId;

    /** 会话标题 */
    private String title;
}
