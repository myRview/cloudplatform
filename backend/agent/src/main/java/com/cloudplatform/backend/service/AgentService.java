package com.cloudplatform.backend.service;

import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;

import java.util.List;

public interface AgentService {

    @SystemMessage(fromResource = "system_message.txt")
    String chat(String message);

    /**
     * @param sessionId 会话ID，用于隔离不同会话的对话记忆（@MemoryId 由 LangChain4j 识别）
     */
    @SystemMessage(fromResource = "system_message.txt")
    String chat(@MemoryId String sessionId, @UserMessage String message);

    @SystemMessage(fromResource = "system_message.txt")
    ResponseRecord chatWithSuggestions(@MemoryId String sessionId, @UserMessage String message);


    ResponseRecord chatWithSuggestions(String message);

    record ResponseRecord(String name, List<String> suggestions) {
    }


    @SystemMessage(fromResource = "system_message.txt")
    Result<String> chatWithRag(String message);

    @SystemMessage(fromResource = "system_message.txt")
    Result<String> chatWithRag(@MemoryId String sessionId, @UserMessage String message);
}
