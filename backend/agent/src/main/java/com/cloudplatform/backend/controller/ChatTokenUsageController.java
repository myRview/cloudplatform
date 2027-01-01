package com.cloudplatform.backend.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.dev33.satoken.annotation.SaCheckRole;
import com.cloudplatform.backend.common.Result;
import com.cloudplatform.backend.enums.RoleCode;
import com.cloudplatform.backend.service.ChatSessionService;
import com.cloudplatform.backend.service.ChatTokenUsageService;
import com.cloudplatform.backend.vo.ChatDailyUsageVO;
import com.cloudplatform.backend.vo.ChatTokenUsageVO;
import com.cloudplatform.backend.vo.ChatUsageStatsVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "问答用量统计", description = "每次问答 token 消耗明细与汇总")
@RestController
@RequestMapping("/usage")
public class ChatTokenUsageController {

    @Autowired
    private ChatTokenUsageService chatTokenUsageService;

    @Autowired
    private ChatSessionService chatSessionService;

    @SaCheckLogin
    @Operation(summary = "查询当前用户的 token 消耗汇总（按模型分组）")
    @GetMapping("/stats")
    public Result<ChatUsageStatsVO> stats() {
        return Result.ok(chatTokenUsageService.stats());
    }

    @SaCheckLogin
    @Operation(summary = "查询指定会话的 token 消耗明细")
    @GetMapping("/list")
    public Result<List<ChatTokenUsageVO>> list(@RequestParam String sessionId) {
        chatSessionService.checkOwner(sessionId);
        return Result.ok(chatTokenUsageService.listBySession(sessionId));
    }

    @SaCheckRole(RoleCode.ADMIN_CODE)
    @Operation(summary = "查询模型消耗明细")
    @GetMapping("/model")
    public Result<List<ChatTokenUsageVO>> selectListByModel(@RequestParam(required = false) String model) {
        return Result.ok(chatTokenUsageService.selectListByModel(model));
    }

    @SaCheckRole(RoleCode.ADMIN_CODE)
    @Operation(summary = "查询指定月份每天的 token 消耗量",
            description = "month 格式 yyyy-MM（不传默认当月），可选 model 按模型筛选；返回当月每天的总消耗及月度汇总")
    @GetMapping("/daily")
    public Result<ChatDailyUsageVO> dailyUsage(@RequestParam(required = false) String month,
                                               @RequestParam(required = false) String model) {
        return Result.ok(chatTokenUsageService.dailyUsage(month, model));
    }


    @SaCheckLogin
    @Operation(summary = "查询当前用户今日的 token 消耗汇总（按模型分组）")
    @GetMapping("/user/count")
    public Result<ChatUsageStatsVO> getUserCount() {
        return Result.ok(chatTokenUsageService.getUserCount());
    }

    @SaCheckLogin
    @Operation(summary = "查询当前用户近 N 天每天的总 token 消耗",
            description = "days 统计天数（1-30，不传默认 7），含今天，按日期升序返回；无消耗的日期返回 0")
    @GetMapping("/user/daily")
    public Result<List<ChatDailyUsageVO.DayUsage>> myDailyUsage(@RequestParam(required = false, defaultValue = "7") Integer days) {
        return Result.ok(chatTokenUsageService.myDailyUsage(days == null ? 7 : days));
    }

}
