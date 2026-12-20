package com.cloudplatform.backend.service;

import com.cloudplatform.backend.dto.AgentChatRequest;
import com.cloudplatform.backend.entity.ChatSessionEntity;

import java.util.List;

/**
 * 对话会话（对话列表）服务，均以当前登录用户为数据边界。
 */
public interface ChatSessionService {

    /**
     * 获取或创建会话记录：首次聊天时自动创建，已存在则刷新（不覆盖标题）。
     *
     * @param sessionId 会话ID
     * @param title     会话标题，仅创建时生效
     */
    ChatSessionEntity getOrCreate(String sessionId, String title);

    /**
     * 查询当前登录用户的会话列表，按更新时间倒序
     */
    List<ChatSessionEntity> listMine();


    /**
     * 删除会话并级联清理该会话的所有消息（校验归属）
     */
    void delete(String sessionId);

    /**
     * 校验会话归属，不属于当前用户抛 403
     */
    void checkOwner(String sessionId);

    /**
     * 重命名会话（校验归属）
     */
    void rename(AgentChatRequest request);
}
