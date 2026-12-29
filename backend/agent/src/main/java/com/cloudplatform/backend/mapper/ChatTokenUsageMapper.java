package com.cloudplatform.backend.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.cloudplatform.backend.entity.ChatTokenUsageEntity;

/**
 * 问答 token 消耗 Mapper，由启动类 @MapperScan 统一注册。
 */
public interface ChatTokenUsageMapper extends BaseMapper<ChatTokenUsageEntity> {
}
