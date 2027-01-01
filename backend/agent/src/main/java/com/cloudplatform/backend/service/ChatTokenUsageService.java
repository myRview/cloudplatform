package com.cloudplatform.backend.service;

import com.cloudplatform.backend.vo.ChatDailyUsageVO;
import com.cloudplatform.backend.vo.ChatTokenUsageVO;
import com.cloudplatform.backend.vo.ChatUsageStatsVO;
import dev.langchain4j.model.output.TokenUsage;

import java.util.List;

/**
 * 每次问答的 token 消耗记录与统计。
 */
public interface ChatTokenUsageService {

    /**
     * 记录一次问答的 token 消耗；用量缺失时也落库（token 字段为 NULL），保证每次问答都有记录。
     *
     * @return 已落库的用量视图，供 SSE 末尾事件下发
     */
    ChatTokenUsageVO record(String sessionId, Integer userId, String modelName,
                            TokenUsage tokenUsage, Integer latencyMs);

    /**
     * 按会话查询 token 消耗明细（按时间升序）
     */
    List<ChatTokenUsageVO> listBySession(String sessionId);

    /**
     * 汇总当前登录用户的 token 消耗，按模型分组
     */
    ChatUsageStatsVO stats();

    List<ChatTokenUsageVO> selectListByModel(String model);

    /**
     * 统计指定月份每天的总 token 消耗（全平台，可选按模型筛选）。
     *
     * @param month 月份，格式 yyyy-MM（可兼容 yyyy-MM-dd）；为空时默认当前月
     * @param model 可选模型名称，与 ModelEnum 一致
     */
    ChatDailyUsageVO dailyUsage(String month, String model);

    /**
     * 汇总当前登录用户今日（自然日）的 token 消耗，按模型分组
     */
    ChatUsageStatsVO getUserCount();

    /**
     * 统计当前登录用户近 N 天（含今天）每天的总 token 消耗，按日期升序。
     *
     * @param days 统计天数，1-30
     */
    List<ChatDailyUsageVO.DayUsage> myDailyUsage(int days);
}
