package com.cloudplatform.backend.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.dto.AgentChatRequest;
import com.cloudplatform.backend.entity.ChatMessageEntity;
import com.cloudplatform.backend.entity.ChatSessionEntity;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mapper.ChatMessageMapper;
import com.cloudplatform.backend.mapper.ChatSessionMapper;
import com.cloudplatform.backend.service.ChatSessionService;
import com.cloudplatform.backend.vo.LoginUserVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 对话会话服务实现，数据按当前登录用户隔离。
 */
@Slf4j
@Service
public class ChatSessionServiceImpl implements ChatSessionService {

    @Autowired
    private ChatSessionMapper chatSessionMapper;

    @Autowired
    private ChatMessageMapper chatMessageMapper;


    @Override
    public ChatSessionEntity getOrCreate(String sessionId, String title) {
        Integer userId = currentUserId();
        ChatSessionEntity exist = chatSessionMapper.selectOne(
                new LambdaQueryWrapper<ChatSessionEntity>()
                        .eq(ChatSessionEntity::getSessionId, sessionId)
                        .eq(ChatSessionEntity::getUserId, userId)
                        .last("limit 1")
        );
        if (exist != null) {
            // 触碰更新时间，使会话列表按最近活跃排序
            this.updateTime(exist.getId());
            return exist;
        }

        ChatSessionEntity entity = new ChatSessionEntity();
        entity.setSessionId(sessionId);
        entity.setUserId(userId);
        entity.setTitle(title);
        try {
            chatSessionMapper.insert(entity);
        } catch (DuplicateKeyException e) {
            log.error("会话ID重复,sessionId:{}", sessionId, e);
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "会话ID重复");
        }catch (Exception e) {
            log.error("创建会话失败,sessionId:{}", sessionId, e);
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "创建会话失败");
        }
        log.info("用户 {} 创建对话会话 {}，标题：{}", userId, sessionId, title);
        return entity;
    }


    @Override
    public List<ChatSessionEntity> listMine() {
        return chatSessionMapper.selectList(
                new LambdaQueryWrapper<ChatSessionEntity>()
                        .eq(ChatSessionEntity::getUserId, currentUserId())
                        .orderByDesc(ChatSessionEntity::getUpdateTime)
        );
    }

    @Override
    public void rename(AgentChatRequest request) {
        String sessionId = request.getSessionId();
        String title = request.getTitle();
        if (StrUtil.isBlank(title) || StrUtil.isBlank(sessionId)) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "会话ID和标题不能为空");
        }
        ChatSessionEntity entity = requireOwned(sessionId);
        entity.setTitle(title);
        chatSessionMapper.updateById(entity);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void delete(String sessionId) {
        requireOwned(sessionId);
        // 级联清理该会话下的所有消息，避免孤儿数据
        chatMessageMapper.delete(new LambdaQueryWrapper<ChatMessageEntity>()
                .eq(ChatMessageEntity::getSessionId, sessionId));
        chatSessionMapper.delete(new LambdaQueryWrapper<ChatSessionEntity>()
                .eq(ChatSessionEntity::getSessionId, sessionId)
                .eq(ChatSessionEntity::getUserId, currentUserId()));
        log.info("会话 {} 及其消息已删除", sessionId);
    }

    @Override
    public void checkOwner(String sessionId) {
        requireOwned(sessionId);
    }

    /**
     * 查询归属当前用户的会话，不存在或不属于当前用户抛 403
     */
    private ChatSessionEntity requireOwned(String sessionId) {
        ChatSessionEntity entity = chatSessionMapper.selectOne(
                new LambdaQueryWrapper<ChatSessionEntity>()
                        .eq(ChatSessionEntity::getSessionId, sessionId)
                        .eq(ChatSessionEntity::getUserId, currentUserId())
                        .last("limit 1")
        );
        if (entity == null) {
            throw new BusinessException(ResultCode.FORBIDDEN, "会话不存在或无权访问");
        }
        return entity;
    }

    /**
     * 获取当前登录用户ID，未登录抛 401（接口受拦截器保护，正常不会走到）
     */
    private Integer currentUserId() {
        LoginUserVO user = LoginUserContext.getCurrentUser();
        if (user == null || user.getId() == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录");
        }
        return user.getId();
    }

    /**
     * 更新会话的更新时间，使会话列表按最近活跃排序
     *
     * @param existId
     */
    private void updateTime(Integer existId) {
        if (existId == null) {
            throw new BusinessException(ResultCode.PARAM_ERROR, "会话ID不能为空");
        }
        ChatSessionEntity exist = new ChatSessionEntity();
        exist.setId(existId);
        exist.setUpdateTime(LocalDateTime.now());
        chatSessionMapper.updateById(exist);
    }
}
