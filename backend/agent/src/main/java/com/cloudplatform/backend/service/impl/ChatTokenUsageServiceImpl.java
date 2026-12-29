package com.cloudplatform.backend.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.entity.ChatTokenUsageEntity;
import com.cloudplatform.backend.enums.ModelEnum;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mapper.ChatTokenUsageMapper;
import com.cloudplatform.backend.service.ChatTokenUsageService;
import com.cloudplatform.backend.vo.ChatTokenUsageVO;
import com.cloudplatform.backend.vo.ChatUsageStatsVO;
import dev.langchain4j.model.output.TokenUsage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

@Slf4j
@Service
public class ChatTokenUsageServiceImpl implements ChatTokenUsageService {

    @Autowired
    private ChatTokenUsageMapper chatTokenUsageMapper;

    @Override
    public ChatTokenUsageVO record(String sessionId, Integer userId, String modelName,
                                   TokenUsage tokenUsage, Integer latencyMs) {
        Integer input = tokenUsage == null ? null : tokenUsage.inputTokenCount();
        Integer output = tokenUsage == null ? null : tokenUsage.outputTokenCount();
        Integer total = tokenUsage == null ? null : tokenUsage.totalTokenCount();
        if (total == null && input != null && output != null) {
            total = input + output;
        }
        if (tokenUsage == null || total == null) {
            log.warn("会话 {} 模型 {} 未返回 token 用量，本次已记录但 token 字段留空", sessionId, modelName);
        }

        ChatTokenUsageEntity entity = new ChatTokenUsageEntity();
        entity.setSessionId(sessionId);
        entity.setUserId(userId);
        entity.setModelName(modelName);
        entity.setInputTokens(input);
        entity.setOutputTokens(output);
        entity.setTotalTokens(total);
        entity.setLatencyMs(latencyMs);
        chatTokenUsageMapper.insert(entity);

        return ChatTokenUsageVO.of(modelName, input, output, total, latencyMs);
    }

    @Override
    public List<ChatTokenUsageVO> listBySession(String sessionId) {
        List<ChatTokenUsageEntity> entities = chatTokenUsageMapper.selectList(
                new LambdaQueryWrapper<ChatTokenUsageEntity>()
                        .eq(ChatTokenUsageEntity::getSessionId, sessionId)
                        .eq(ChatTokenUsageEntity::getUserId, currentUserId())
                        .orderByAsc(ChatTokenUsageEntity::getCreateTime)
        );
        List<ChatTokenUsageVO> result = new ArrayList<>(entities.size());
        for (ChatTokenUsageEntity entity : entities) {
            result.add(ChatTokenUsageVO.of(entity.getModelName(), entity.getInputTokens(),
                    entity.getOutputTokens(), entity.getTotalTokens(), entity.getLatencyMs()));
        }
        return result;
    }

    @Override
    public ChatUsageStatsVO stats() {
        List<ChatTokenUsageEntity> entities = chatTokenUsageMapper.selectList(
                new LambdaQueryWrapper<ChatTokenUsageEntity>()
                        .eq(ChatTokenUsageEntity::getUserId, currentUserId())
                        .select(ChatTokenUsageEntity::getModelName, ChatTokenUsageEntity::getInputTokens,
                                ChatTokenUsageEntity::getOutputTokens, ChatTokenUsageEntity::getTotalTokens)
        );
        ChatUsageStatsVO stats = new ChatUsageStatsVO();
        stats.setTotalRequests(entities.size());
        Map<String, ChatUsageStatsVO.ModelUsage> byModel = new HashMap<>();
        for (ChatTokenUsageEntity entity : entities) {
            long input = entity.getInputTokens() == null ? 0 : entity.getInputTokens();
            long output = entity.getOutputTokens() == null ? 0 : entity.getOutputTokens();
            long total = entity.getTotalTokens() == null ? 0 : entity.getTotalTokens();
            if (entity.getTotalTokens() != null) {
                stats.setUsageReportedCount(stats.getUsageReportedCount() + 1);
            }
            stats.setTotalInputTokens(stats.getTotalInputTokens() + input);
            stats.setTotalOutputTokens(stats.getTotalOutputTokens() + output);
            stats.setTotalTokens(stats.getTotalTokens() + total);

            ChatUsageStatsVO.ModelUsage item = byModel.computeIfAbsent(entity.getModelName(), name -> {
                ChatUsageStatsVO.ModelUsage created = new ChatUsageStatsVO.ModelUsage();
                created.setModelName(name);
                return created;
            });
            item.setRequests(item.getRequests() + 1);
            item.setInputTokens(item.getInputTokens() + input);
            item.setOutputTokens(item.getOutputTokens() + output);
            item.setTotalTokens(item.getTotalTokens() + total);
        }
        List<ChatUsageStatsVO.ModelUsage> list = new ArrayList<>(byModel.values());
        list.sort(Comparator.comparingLong(ChatUsageStatsVO.ModelUsage::getTotalTokens).reversed());
        stats.setByModel(list);
        return stats;
    }

    @Override
    public List<ChatTokenUsageVO> selectListByModel(String model) {
        ModelEnum modelEnum = ModelEnum.getEnumByCode(model);
        if (modelEnum == null) {
            return Collections.emptyList();
        }
        List<ChatTokenUsageEntity> entities = chatTokenUsageMapper.selectList(
                new LambdaQueryWrapper<ChatTokenUsageEntity>()
                        .eq(ChatTokenUsageEntity::getModelName, modelEnum.getModeCode())
                        .select(ChatTokenUsageEntity::getInputTokens, ChatTokenUsageEntity::getOutputTokens, ChatTokenUsageEntity::getTotalTokens)
        );
        if (CollectionUtil.isNotEmpty(entities)) {
            return entities.stream().map(entity -> ChatTokenUsageVO.of(modelEnum.getModelName(), entity.getInputTokens(), entity.getOutputTokens(), entity.getTotalTokens(), null)).collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    private Integer currentUserId() {
        var user = LoginUserContext.getCurrentUser();
        if (user == null || user.getId() == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录");
        }
        return user.getId();
    }
}
