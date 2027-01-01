package com.cloudplatform.backend.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.entity.ChatTokenUsageEntity;
import com.cloudplatform.backend.enums.ModelEnum;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mapper.ChatTokenUsageMapper;
import com.cloudplatform.backend.service.ChatTokenUsageService;
import com.cloudplatform.backend.vo.ChatDailyUsageVO;
import com.cloudplatform.backend.vo.ChatTokenUsageVO;
import com.cloudplatform.backend.vo.ChatUsageStatsVO;
import dev.langchain4j.model.output.TokenUsage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;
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
        return aggregateByModel(entities);
    }


    @Override
    public List<ChatTokenUsageVO> selectListByModel(String model) {
        LambdaQueryWrapper<ChatTokenUsageEntity> queryWrapper = new LambdaQueryWrapper<>();
        if (StrUtil.isNotBlank(model)) {
            ModelEnum modelEnum = ModelEnum.getEnumByCode(model);
            if (modelEnum == null) {
                return Collections.emptyList();
            }
            queryWrapper.eq(ChatTokenUsageEntity::getModelName, modelEnum.getModeCode());
        }
        queryWrapper.select(ChatTokenUsageEntity::getModelName, ChatTokenUsageEntity::getInputTokens,
                ChatTokenUsageEntity::getOutputTokens, ChatTokenUsageEntity::getTotalTokens);
        List<ChatTokenUsageEntity> entities = chatTokenUsageMapper.selectList(queryWrapper);
        if (CollectionUtil.isNotEmpty(entities)) {
            return entities.stream()
                    .map(entity -> ChatTokenUsageVO.of(entity.getModelName(), entity.getInputTokens(),
                            entity.getOutputTokens(), entity.getTotalTokens(), null))
                    .collect(Collectors.toList());
        }
        return Collections.emptyList();
    }

    @Override
    public ChatDailyUsageVO dailyUsage(String month, String model) {
        YearMonth yearMonth = parseMonth(month);
        ChatDailyUsageVO result = new ChatDailyUsageVO();
        result.setMonth(yearMonth.format(DateTimeFormatter.ofPattern("yyyy-MM")));

        // 预生成当月每一天，保证无消耗的日期也返回 0，便于前端直接绘制连续趋势图
        List<ChatDailyUsageVO.DayUsage> days = new ArrayList<>(yearMonth.lengthOfMonth());
        Map<LocalDate, ChatDailyUsageVO.DayUsage> dayMap = new HashMap<>();
        for (int day = 1; day <= yearMonth.lengthOfMonth(); day++) {
            LocalDate date = yearMonth.atDay(day);
            ChatDailyUsageVO.DayUsage item = ChatDailyUsageVO.DayUsage.of(
                    date.format(DateTimeFormatter.ISO_LOCAL_DATE), day);
            days.add(item);
            dayMap.put(date, item);
        }
        result.setDays(days);

        if (StrUtil.isNotBlank(model) && ModelEnum.getEnumByCode(model) == null) {
            return result;
        }

        LocalDateTime start = yearMonth.atDay(1).atStartOfDay();
        LocalDateTime end = yearMonth.plusMonths(1).atDay(1).atStartOfDay();
        LambdaQueryWrapper<ChatTokenUsageEntity> wrapper = new LambdaQueryWrapper<ChatTokenUsageEntity>()
                .ge(ChatTokenUsageEntity::getCreateTime, start)
                .lt(ChatTokenUsageEntity::getCreateTime, end)
                .select(ChatTokenUsageEntity::getCreateTime, ChatTokenUsageEntity::getInputTokens,
                        ChatTokenUsageEntity::getOutputTokens, ChatTokenUsageEntity::getTotalTokens);
        if (StrUtil.isNotBlank(model)) {
            wrapper.eq(ChatTokenUsageEntity::getModelName, ModelEnum.getEnumByCode(model).getModeCode());
        }
        List<ChatTokenUsageEntity> entities = chatTokenUsageMapper.selectList(wrapper);
        for (ChatTokenUsageEntity entity : entities) {
            if (entity.getCreateTime() == null) {
                continue;
            }
            ChatDailyUsageVO.DayUsage item = dayMap.get(entity.getCreateTime().toLocalDate());
            if (item == null) {
                continue;
            }
            item.setRequests(item.getRequests() + 1);
            item.setInputTokens(item.getInputTokens() + (entity.getInputTokens() == null ? 0 : entity.getInputTokens()));
            item.setOutputTokens(item.getOutputTokens() + (entity.getOutputTokens() == null ? 0 : entity.getOutputTokens()));
            item.setTotalTokens(item.getTotalTokens() + (entity.getTotalTokens() == null ? 0 : entity.getTotalTokens()));
        }
        for (ChatDailyUsageVO.DayUsage item : days) {
            result.setRequests(result.getRequests() + item.getRequests());
            result.setInputTokens(result.getInputTokens() + item.getInputTokens());
            result.setOutputTokens(result.getOutputTokens() + item.getOutputTokens());
            result.setTotalTokens(result.getTotalTokens() + item.getTotalTokens());
        }
        return result;
    }

    @Override
    public List<ChatDailyUsageVO.DayUsage> myDailyUsage(int days) {
        int limit = Math.min(Math.max(days, 1), 30);
        LocalDate today = LocalDate.now();
        LocalDate start = today.minusDays(limit - 1L);

        // 预生成每天的占位，保证无消耗的日期也返回 0，前端可直接绘制连续趋势
        List<ChatDailyUsageVO.DayUsage> result = new ArrayList<>(limit);
        Map<LocalDate, ChatDailyUsageVO.DayUsage> dayMap = new HashMap<>(limit);
        for (int i = 0; i < limit; i++) {
            LocalDate date = start.plusDays(i);
            ChatDailyUsageVO.DayUsage item = ChatDailyUsageVO.DayUsage.of(
                    date.format(DateTimeFormatter.ISO_LOCAL_DATE), date.getDayOfMonth());
            result.add(item);
            dayMap.put(date, item);
        }

        List<ChatTokenUsageEntity> entities = chatTokenUsageMapper.selectList(
                new LambdaQueryWrapper<ChatTokenUsageEntity>()
                        .eq(ChatTokenUsageEntity::getUserId, currentUserId())
                        .ge(ChatTokenUsageEntity::getCreateTime, start.atStartOfDay())
                        .lt(ChatTokenUsageEntity::getCreateTime, today.plusDays(1).atStartOfDay())
                        .select(ChatTokenUsageEntity::getCreateTime, ChatTokenUsageEntity::getInputTokens,
                                ChatTokenUsageEntity::getOutputTokens, ChatTokenUsageEntity::getTotalTokens)
        );
        for (ChatTokenUsageEntity entity : entities) {
            if (entity.getCreateTime() == null) {
                continue;
            }
            ChatDailyUsageVO.DayUsage item = dayMap.get(entity.getCreateTime().toLocalDate());
            if (item == null) {
                continue;
            }
            item.setRequests(item.getRequests() + 1);
            item.setInputTokens(item.getInputTokens() + (entity.getInputTokens() == null ? 0 : entity.getInputTokens()));
            item.setOutputTokens(item.getOutputTokens() + (entity.getOutputTokens() == null ? 0 : entity.getOutputTokens()));
            item.setTotalTokens(item.getTotalTokens() + (entity.getTotalTokens() == null ? 0 : entity.getTotalTokens()));
        }
        return result;
    }



    @Override
    public ChatUsageStatsVO getUserCount() {
        LocalDateTime start = LocalDate.now().atStartOfDay();
        LocalDateTime end = start.plusDays(1);
        List<ChatTokenUsageEntity> entities = chatTokenUsageMapper.selectList(
                new LambdaQueryWrapper<ChatTokenUsageEntity>()
                        .eq(ChatTokenUsageEntity::getUserId, currentUserId())
                        .ge(ChatTokenUsageEntity::getCreateTime, start)
                        .lt(ChatTokenUsageEntity::getCreateTime, end)
                        .select(ChatTokenUsageEntity::getModelName, ChatTokenUsageEntity::getInputTokens,
                                ChatTokenUsageEntity::getOutputTokens, ChatTokenUsageEntity::getTotalTokens)
        );
        return aggregateByModel(entities);
    }

    /**
     * 按模型分组聚合用量明细：次数、输入/输出/总 token 与总计
     */
    private ChatUsageStatsVO aggregateByModel(List<ChatTokenUsageEntity> entities) {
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

    private YearMonth parseMonth(String month) {
        if (StrUtil.isBlank(month)) {
            return YearMonth.now();
        }
        String text = month.trim();
        // 支持 yyyy-MM，也兼容前端直接传 yyyy-MM-dd / ISO 时间字符串
        String ym = text.length() >= 10 ? text.substring(0, 7) : text;
        if (!Pattern.matches("\\d{4}-(0[1-9]|1[0-2])", ym)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "月份格式不正确，应为 yyyy-MM");
        }
        try {
            return YearMonth.parse(ym);
        } catch (DateTimeParseException e) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "月份格式不正确，应为 yyyy-MM");
        }
    }

    private Integer currentUserId() {
        var user = LoginUserContext.getCurrentUser();
        if (user == null || user.getId() == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录");
        }
        return user.getId();
    }
}
