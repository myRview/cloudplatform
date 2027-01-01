package com.cloudplatform.backend.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.dto.AgentChatRequest;
import com.cloudplatform.backend.entity.ChatSessionEntity;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.factory.ModelChatServiceRegistry;
import com.cloudplatform.backend.service.AgentChatService;
import com.cloudplatform.backend.service.ChatSessionService;
import com.cloudplatform.backend.service.ChatTokenUsageService;
import com.cloudplatform.backend.service.ModelChatService;
import com.cloudplatform.backend.vo.ChatTokenUsageVO;
import dev.langchain4j.model.output.TokenUsage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import reactor.core.publisher.Flux;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Service
public class AgentChatServiceImpl implements AgentChatService {

    @Autowired
    private ChatSessionService chatSessionService;

    @Autowired
    private ModelChatServiceRegistry modelChatServiceRegistry;

    @Autowired
    private ChatTokenUsageService chatTokenUsageService;

    @Override
    public Flux<ServerSentEvent<String>> chat(AgentChatRequest request) {
        if (request == null || StrUtil.isBlank(request.getMessage())) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "消息不能为空");
        }
        String message = request.getMessage();
        String sessionId = request.getSessionId();
        String title = StringUtils.hasText(message)
                ? (message.length() > 30 ? message.substring(0, 30) + "..." : message)
                : "新对话";
        if (StrUtil.isBlank(sessionId)) {
            sessionId = UUID.randomUUID().toString();
        }
        ChatSessionEntity session = chatSessionService.getOrCreate(sessionId, title);
        final String finalSessionId = sessionId;
        final String modelName = request.getModel();
        long startedAt = System.currentTimeMillis();
        AtomicReference<TokenUsage> usageRef = new AtomicReference<>();
        AtomicReference<ChatTokenUsageVO> savedUsageRef = new AtomicReference<>();
        ModelChatService modelChatService = modelChatServiceRegistry.resolveWithUsageListener(
                modelName, request.getTemperature(), usageRef::set);

        Flux<String> answerFlux = modelChatService.chatWithStream(sessionId, message)
                .doOnComplete(() -> {
                    try {
                        int latencyMs = (int) (System.currentTimeMillis() - startedAt);
                        savedUsageRef.set(chatTokenUsageService.record(
                                finalSessionId, session.getUserId(), modelName, usageRef.get(), latencyMs));
                    } catch (Exception e) {
                        // 用量落库失败不应影响已经流式输出的正文
                        log.error("会话 {} 记录 token 用量失败", finalSessionId, e);
                    }
                })
                .doOnError(e -> log.warn("会话 {} 流式问答异常，未记录 token 用量", finalSessionId, e));

        // 文本块使用默认 SSE data，末尾追加具名 token_usage 事件（JSON），与正文严格区分
        return Flux.concat(
                answerFlux.map(chunk -> ServerSentEvent.<String>builder().data(chunk).build()),
                Flux.defer(() -> {
                    ChatTokenUsageVO usage = savedUsageRef.get();
                    if (usage == null) {
                        return Flux.empty();
                    }
                    return Flux.just(ServerSentEvent.<String>builder()
                            .event("token_usage")
                            .data(JSONUtil.toJsonStr(usage))
                            .build());
                })
        );
    }
}
