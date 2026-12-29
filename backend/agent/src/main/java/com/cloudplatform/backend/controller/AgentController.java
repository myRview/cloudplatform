package com.cloudplatform.backend.controller;

import cn.hutool.core.util.StrUtil;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.dto.AgentChatRequest;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.factory.ModelChatServiceRegistry;
import com.cloudplatform.backend.entity.ChatSessionEntity;
import com.cloudplatform.backend.memory.MysqlChatMemoryStore;
import com.cloudplatform.backend.service.ChatSessionService;
import com.cloudplatform.backend.service.ChatTokenUsageService;
import com.cloudplatform.backend.service.ModelChatService;
import com.cloudplatform.backend.vo.ChatMessageVO;
import com.cloudplatform.backend.vo.ChatTokenUsageVO;
import cn.hutool.json.JSONUtil;
import dev.langchain4j.data.image.Image;
import dev.langchain4j.data.message.*;
import dev.langchain4j.model.openai.OpenAiImageModel;
import dev.langchain4j.model.output.FinishReason;
import dev.langchain4j.model.output.Response;
import dev.langchain4j.model.output.TokenUsage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.codec.ServerSentEvent;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Tag(name = "智能助手", description = "智能助手相关接口")
@RestController
public class AgentController {
//
//    @Autowired
//    private AgentService agentService;

    @Autowired
    private MysqlChatMemoryStore chatMemoryStore;

    @Autowired
    private ChatSessionService chatSessionService;

    @Autowired
    private ModelChatServiceRegistry modelChatServiceRegistry;

    @Autowired
    private ChatTokenUsageService chatTokenUsageService;

    @Operation(summary = "智能助手聊天接口（SSE 流式输出，支持指定模型，末尾下发 token_usage 事件）")
    @PostMapping("/chat")
    public Flux<ServerSentEvent<String>> chat(@RequestBody AgentChatRequest request) {
        String message = request.getMessage();
        String sessionId = request.getSessionId();

        if (StrUtil.isBlank(message)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "消息不能为空");
        }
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


//    @Deprecated
//    @Operation(summary = "智能助手聊天接口(流式输出)")
//    @PostMapping("/stream")
//    public Flux<ServerSentEvent<String>> chatWithStream(@RequestBody AgentChatRequest request) {
//        // 首次聊天自动创建对话记录，标题取消息前 30 字
//        String message = request.getMessage();
//        String sessionId = request.getSessionId();
//
//        if (StrUtil.isBlank(message)) {
//            throw new BusinessException(ResultCode.PARAM_ERROR.getCode(), "消息不能为空");
//        }
//        String title = StringUtils.hasText(message)
//                ? (message.length() > 30 ? message.substring(0, 30) + "..." : message)
//                : "新对话";
//        if (StrUtil.isBlank(sessionId)) {
//            sessionId = UUID.randomUUID().toString();
//        }
//        chatSessionService.getOrCreate(sessionId, title);
//        Flux<String> chattedWithStream = agentService.chatWithStream(sessionId, message);
//        return chattedWithStream.map(chunk -> ServerSentEvent.<String>builder()
//                .data(chunk)
//                .build()
//        );
//    }

    @Operation(summary = "查询会话历史消息")
    @GetMapping("/history")
    public Result<List<ChatMessageVO>> history(@RequestParam String sessionId) {
        chatSessionService.checkOwner(sessionId);
        List<ChatMessageVO> messages = new ArrayList<>();
        for (ChatMessage message : chatMemoryStore.getMessages(sessionId)) {
            ChatMessageVO vo = toVO(message);
            if (vo != null) {
                messages.add(vo);
            }
        }
        return Result.ok(messages);
    }

    @Operation(summary = "清空会话对话记忆（仅清空消息，保留会话记录）")
    @DeleteMapping("/memory")
    public Result<Void> clearMemory(@RequestParam String sessionId) {
        chatSessionService.checkOwner(sessionId);
        chatMemoryStore.deleteMessages(sessionId);
        return Result.ok(null);
    }

    //图像生成
    @Operation(summary = "图像生成")
    @PostMapping("/image")
    public Result<String> image(@RequestBody AgentChatRequest request) {
        OpenAiImageModel imageModel = modelChatServiceRegistry.getImageModel(request.getModel());
        Response<Image> response = imageModel.generate(request.getMessage());
        Image content = response.content();
        FinishReason finishReason = response.finishReason();
        Map<String, Object> metadata = response.metadata();
        TokenUsage tokenUsage = response.tokenUsage();
        return Result.ok(content.url().toString());
    }

    /**
     * 把 LangChain4j 消息转换成可由 Jackson 序列化的 VO。
     * 系统提示与工具调用结果属于内部上下文，不返回给前端。
     */
    private static ChatMessageVO toVO(ChatMessage message) {
        ChatMessageType type = message.type();
        if (type == ChatMessageType.SYSTEM || type == ChatMessageType.TOOL_EXECUTION_RESULT) {
            return null;
        }
        String role;
        String content;
        if (message instanceof UserMessage userMessage) {
            role = "user";
            content = userMessage.hasSingleText()
                    ? userMessage.singleText()
                    : userMessage.contents().toString();
        } else if (message instanceof AiMessage aiMessage) {
            role = "assistant";
            content = aiMessage.text() != null ? aiMessage.text() : "";
        } else if (message instanceof SystemMessage systemMessage) {
            role = "system";
            content = systemMessage.text();
        } else if (message instanceof ToolExecutionResultMessage toolMessage) {
            role = "tool";
            content = toolMessage.text();
        } else {
            role = type.name().toLowerCase();
            content = String.valueOf(message);
        }
        return ChatMessageVO.of(role, content, type.name());
    }
}
