package com.cloudplatform.backend.service;

import com.cloudplatform.backend.guardrails.MyInputGuardrail;
import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import dev.langchain4j.service.guardrail.InputGuardrails;
import reactor.core.publisher.Flux;

import java.util.List;

/**
 * 按指定模型执行的对话 AI 服务。
 * 与 {@link AgentService} 分离，便于按 modelName/temperature 动态装配独立实例。
 */
public interface ModelChatService {

    @SystemMessage(fromResource = "system_message.txt")
    String chat(@MemoryId String sessionId, @UserMessage String message);

    @InputGuardrails(MyInputGuardrail.class)
    @SystemMessage(fromResource = "system_message.txt")
    Flux<String> chatWithStream(@MemoryId String sessionId, @UserMessage String message);

    @SystemMessage(fromResource = "system_message.txt")
    Result<List<String>> chatMessage(@MemoryId String sessionId, @UserMessage String message);
}
