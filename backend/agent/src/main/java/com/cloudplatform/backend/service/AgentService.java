package com.cloudplatform.backend.service;

import dev.langchain4j.model.chat.request.ChatRequest;
import dev.langchain4j.model.chat.response.ChatResponse;
import dev.langchain4j.service.MemoryId;
import dev.langchain4j.service.Result;
import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.UserMessage;
import reactor.core.publisher.Flux;

import java.util.List;

@Deprecated
public interface AgentService {

    @SystemMessage(fromResource = "system_message.txt")
    Flux<String> chatWithStream(@MemoryId String sessionId, @UserMessage String message);


    @SystemMessage(fromResource = "system_message.txt")
    ChatResponse chat(ChatRequest chatRequest);


    @SystemMessage(fromResource = "system_message.txt")
    ResponseRecord chatWithSuggestions(@MemoryId String sessionId, @UserMessage String message);

    record ResponseRecord(String name, List<String> suggestions) {
    }


    @SystemMessage(fromResource = "system_message.txt")
    Result<String> chatWithRag(String message);

    @SystemMessage(fromResource = "system_message.txt")
    Result<String> chatWithRag(@MemoryId String sessionId, @UserMessage String message);
}
