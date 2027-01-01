package com.cloudplatform.backend.service;

import com.cloudplatform.backend.dto.AgentChatRequest;
import org.springframework.http.codec.ServerSentEvent;
import reactor.core.publisher.Flux;

/**
 * 智能助手流式对话服务。
 */
public interface AgentChatService {

    /**
     * 执行流式问答，返回 SSE 事件流；正文以默认 data 输出，末尾追加具名 token_usage 事件。
     */
    Flux<ServerSentEvent<String>> chat(AgentChatRequest request);
}
