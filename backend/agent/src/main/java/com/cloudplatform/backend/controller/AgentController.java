package com.cloudplatform.backend.controller;

import cn.hutool.core.util.StrUtil;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.dto.AgentChatRequest;
import com.cloudplatform.backend.memory.MysqlChatMemoryStore;
import com.cloudplatform.backend.service.AgentService;
import com.cloudplatform.backend.service.ChatSessionService;
import com.cloudplatform.backend.vo.ChatMessageVO;
import dev.langchain4j.data.message.AiMessage;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageType;
import dev.langchain4j.data.message.SystemMessage;
import dev.langchain4j.data.message.ToolExecutionResultMessage;
import dev.langchain4j.data.message.UserMessage;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Tag(name = "智能助手", description = "智能助手相关接口")
@RestController
@RequestMapping("/agent")
public class AgentController {

    @Autowired
    private AgentService agentService;

    @Autowired
    private MysqlChatMemoryStore chatMemoryStore;

    @Autowired
    private ChatSessionService chatSessionService;

    @Operation(summary = "智能助手聊天接口")
    @PostMapping("/chat")
    public Result<String> chat(@RequestBody AgentChatRequest request) {
        // 首次聊天自动创建对话记录，标题取消息前 30 字
        String message = request.getMessage();
        String sessionId = request.getSessionId();

        if (StrUtil.isBlank(message)) {
            return Result.fail(ResultCode.PARAM_ERROR.getCode(), "消息不能为空");
        }
        String title = StringUtils.hasText(message)
                ? (message.length() > 30 ? message.substring(0, 30) + "..." : message)
                : "新对话";
        if (StrUtil.isBlank(sessionId)) {
            sessionId = UUID.randomUUID().toString();
        }
        chatSessionService.getOrCreate(sessionId, title);
        String responseMsg = agentService.chat(sessionId, message);
        return Result.ok(responseMsg);
    }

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
