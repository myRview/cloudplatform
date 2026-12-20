package com.cloudplatform.backend.controller;

import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.dto.AgentChatRequest;
import com.cloudplatform.backend.entity.ChatSessionEntity;
import com.cloudplatform.backend.service.ChatSessionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Tag(name = "对话会话管理", description = "用户对话列表记录相关接口")
@RestController
@RequestMapping("/agent/session")
public class ChatSessionController {

    @Autowired
    private ChatSessionService chatSessionService;

    @Operation(summary = "查询我的对话列表")
    @GetMapping("/list")
    public Result<List<ChatSessionEntity>> list() {
        return Result.ok(chatSessionService.listMine());
    }

    @Operation(summary = "重命名会话")
    @PostMapping("/rename")
    public Result<Void> rename(@RequestBody AgentChatRequest request) {
        chatSessionService.rename(request);
        return Result.ok(null);
    }

    @Operation(summary = "删除会话（级联删除消息）")
    @DeleteMapping("/delete")
    public Result<Void> delete(@RequestParam String sessionId) {
        chatSessionService.delete(sessionId);
        return Result.ok(null);
    }
}
