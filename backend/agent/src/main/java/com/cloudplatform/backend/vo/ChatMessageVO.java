package com.cloudplatform.backend.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;

/**
 * 会话历史消息视图对象。
 *
 * <p>不要把 LangChain4j 的 {@code ChatMessage} 直接作为接口返回值：
 * 这些类是“空 Bean”（只有 getter 之外无 Jackson 可识别属性），
 * 直接序列化会触发 InvalidDefinitionException / HttpMessageConversionException。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ChatMessageVO implements Serializable {

    @Schema(description = "消息角色：system-系统提示，user-用户，assistant-助手，tool-工具执行结果")
    private String role;

    @Schema(description = "消息内容")
    private String content;

    @Schema(description = "LangChain4j 原始消息类型")
    private String type;

    public static ChatMessageVO of(String role, String content, String type) {
        return new ChatMessageVO(role, content, type);
    }
}
