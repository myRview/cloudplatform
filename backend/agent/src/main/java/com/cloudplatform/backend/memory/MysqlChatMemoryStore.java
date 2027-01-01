package com.cloudplatform.backend.memory;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudplatform.backend.entity.ChatMessageEntity;
import com.cloudplatform.backend.service.ChatMessageService;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 基于 MySQL 的对话记忆存储，实现 LangChain4j 标准 SPI {@link ChatMemoryStore}。
 *
 * <p>与 {@code MessageWindowChatMemory} 配合：窗口内消息发生任何变更时，
 * 框架会调用 {@link #updateMessages(Object, List)} 全量覆盖该会话的消息，
 * 因此这里采用「先删后插 + 事务」保证一致性。
 *
 * <p>sessionId 由调用方通过 ChatMemory.id() 传入，实现多会话隔离。
 */
@Slf4j
@Component
public class MysqlChatMemoryStore implements ChatMemoryStore {

    @Autowired
    private ChatMessageService chatMessageService;

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        String sessionId = String.valueOf(memoryId);
        List<ChatMessageEntity> entities = chatMessageService.list(
                new LambdaQueryWrapper<ChatMessageEntity>()
                        .eq(ChatMessageEntity::getSessionId, sessionId)
                        .orderByAsc(ChatMessageEntity::getMessageIndex)
        );
        List<ChatMessage> messages = new ArrayList<>(entities.size());
        for (ChatMessageEntity entity : entities) {
            try {
                messages.add(ChatMessageDeserializer.messageFromJson(entity.getMessageJson()));
            } catch (Exception e) {
                log.warn("会话 {} 消息反序列化失败，id={}，已跳过", sessionId, entity.getId(), e);
            }
        }
        return messages;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateMessages(Object memoryId, List<ChatMessage> messages) {
        String sessionId = String.valueOf(memoryId);
        // 全量替换：先删除该会话的旧消息
        chatMessageService.remove(new LambdaQueryWrapper<ChatMessageEntity>()
                .eq(ChatMessageEntity::getSessionId, sessionId));

        if (messages == null || messages.isEmpty()) {
            return;
        }
        // 再按窗口顺序逐条写入，messageIndex 保证读取顺序
        List<ChatMessageEntity> msgList = new ArrayList<>(messages.size());
        int index = 0;
        for (ChatMessage message : messages) {
            ChatMessageEntity entity = new ChatMessageEntity();
            entity.setSessionId(sessionId);
            entity.setMessageIndex(index++);
            entity.setMessageType(message.type().name());
            entity.setMessageJson(ChatMessageSerializer.messageToJson(message));
            msgList.add(entity);
//            chatMessageService.insert(entity);
        }
        chatMessageService.saveBatch(msgList);
        log.debug("会话 {} 对话消息已持久化，共 {} 条", sessionId, messages.size());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMessages(Object memoryId) {
        String sessionId = String.valueOf(memoryId);
        chatMessageService.remove(new LambdaQueryWrapper<ChatMessageEntity>()
                .eq(ChatMessageEntity::getSessionId, sessionId));
        log.info("会话 {} 对话消息已清空", sessionId);
    }
}
