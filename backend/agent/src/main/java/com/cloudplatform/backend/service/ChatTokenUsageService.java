package com.cloudplatform.backend.service;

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
}
