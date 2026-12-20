package com.cloudplatform.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cloudplatform.backend.entity.ChatMessageEntity;

/**
 * 对话消息 Mapper，由启动类 @MapperScan 统一注册。
 */
public interface ChatMessageMapper extends BaseMapper<ChatMessageEntity> {
}
