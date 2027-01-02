package com.cloudplatform.backend.memory;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.cloudplatform.backend.entity.ChatMessageEntity;
import com.cloudplatform.backend.service.ChatMessageService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.TextNode;
import dev.langchain4j.data.message.ChatMessage;
import dev.langchain4j.data.message.ChatMessageDeserializer;
import dev.langchain4j.data.message.ChatMessageSerializer;
import dev.langchain4j.store.memory.chat.ChatMemoryStore;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

/**
 * 基于 MySQL 的对话记忆存储，实现 LangChain4j 标准 SPI {@link ChatMemoryStore}。
 *
 * <p>增量追加设计（替代全量「先删后插」）：
 * <ul>
 *   <li>每次写入通过最长连续段对齐找出与库中已有消息一致的前缀，仅 append 真正新增的消息，
 *       窗口未变化时零写入，避免几十轮对话每轮重写全量消息带来的写放大；</li>
 *   <li>对话历史只增不删（除显式清空或超出保留条数时裁剪最旧消息），并发请求不会互相覆盖；</li>
 *   <li>{@code MessageWindowChatMemory} 仍按 maxMessages 截取窗口，读取时只取最近若干条。</li>
 * </ul>
 *
 * <p>注意：{@code c_chat_message.message_json} 为 MySQL JSON 列，MySQL 会在写入时
 * 重排键顺序并规范化空白（如 {@code {"text":"x"}} → {@code {"text": "x"}}），
 * 因此对齐比较必须使用 JSON 语义树（{@link JsonNode}）而非原始字符串，
 * 否则每轮都会误判为「全新消息」而把整个窗口重复插入。
 *
 * <p>同一会话的写入使用 Redisson {@link RLock} 分布式锁串行化（看门狗自动续期）。
 * Redis 不可用时降级为无锁增量追加（连续段对齐仍保证不丢消息），不阻断主链路。
 */
@Slf4j
@Component
public class MysqlChatMemoryStore implements ChatMemoryStore {

    /**
     * 会话级写入锁前缀：chat:lock:{sessionId}
     */
    private static final String LOCK_KEY_PREFIX = "chat:lock:";
    /**
     * 获取锁最大等待时间（毫秒）
     */
    private static final long LOCK_WAIT_MS = 250L;

    /**
     * 单次读取消息上限（窗口仅需 10 条，留足余量并限制查询体积）
     */
    private static final int READ_LIMIT = 50;
    /**
     * 单会话数据库保留消息上限，超出后裁剪最旧消息，防止无界增长
     */
    private static final int MAX_STORED_MESSAGES = 200;

    /**
     * 线程安全，仅用于 JSON 语义比对
     */
    private static final ObjectMapper JSON_MAPPER = new ObjectMapper();

    @Autowired
    private ChatMessageService chatMessageService;

    @Autowired
    private RedissonClient redissonClient;

    @Override
    public List<ChatMessage> getMessages(Object memoryId) {
        String sessionId = String.valueOf(memoryId);
        List<ChatMessageEntity> entities = chatMessageService.list(
                new LambdaQueryWrapper<ChatMessageEntity>()
                        .eq(ChatMessageEntity::getSessionId, sessionId)
                        .orderByDesc(ChatMessageEntity::getMessageIndex)
                        .last("limit " + READ_LIMIT)
                        .select(ChatMessageEntity::getSessionId, ChatMessageEntity::getMessageIndex, ChatMessageEntity::getMessageType,
                                ChatMessageEntity::getMessageJson, ChatMessageEntity::getId)
        );
        Collections.reverse(entities);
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
        RLock lock = acquireLock(LOCK_KEY_PREFIX + sessionId);
        try {
            appendIncrementally(sessionId, messages);
        } finally {
            releaseLockAfterTransaction(lock);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteMessages(Object memoryId) {
        String sessionId = String.valueOf(memoryId);
        RLock lock = acquireLock(LOCK_KEY_PREFIX + sessionId);
        try {
            chatMessageService.remove(new LambdaQueryWrapper<ChatMessageEntity>()
                    .eq(ChatMessageEntity::getSessionId, sessionId));
            log.info("会话 {} 对话消息已清空", sessionId);
        } finally {
            releaseLockAfterTransaction(lock);
        }
    }

    /**
     * 事务提交或回滚完成后才释放 Redisson 锁，避免其他请求在提交前读到旧快照
     */
    private void releaseLockAfterTransaction(RLock lock) {
        if (lock == null) {
            return;
        }
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    unlockSafely(lock);
                }
            });
        } else {
            unlockSafely(lock);
        }
    }

    private void unlockSafely(RLock lock) {
        try {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        } catch (Exception e) {
            log.warn("Redisson 释放会话锁失败, key={}", lock.getName(), e);
        }
    }

    /**
     * 获取 Redisson 会话锁（不指定租期，由看门狗自动续期）；失败时降级为无锁增量追加
     */
    private RLock acquireLock(String lockKey) {
        RLock lock = redissonClient.getLock(lockKey);
        try {
            if (lock.tryLock(LOCK_WAIT_MS, TimeUnit.MILLISECONDS)) {
                return lock;
            }
            log.warn("会话写入锁等待超时，key={}，降级为无锁增量追加", lockKey);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.warn("会话写入锁获取被中断，key={}，降级为无锁增量追加", lockKey);
        } catch (Exception e) {
            log.warn("Redisson 会话锁异常，key={}，降级为无锁增量追加", lockKey, e);
        }
        return null;
    }

    /**
     * 后缀对齐增量追加：
     * 找到库中尾部消息与待写入列表头部的最长重合段，只插入剩余的新消息。
     * 这样 MessageWindowChatMemory 滑窗淘汰旧消息时不会触发整窗重写，
     * 并发写入时也不会用旧快照覆盖其他请求已经追加的消息。
     */
    private void appendIncrementally(String sessionId, List<ChatMessage> messages) {
        if (messages == null || messages.isEmpty()) {
            return;
        }
        List<PendingMessage> incoming = new ArrayList<>(messages.size());
        for (ChatMessage message : messages) {
            String json = ChatMessageSerializer.messageToJson(message);
            incoming.add(new PendingMessage(message.type().name(), json, parseJson(json)));
        }

        List<ChatMessageEntity> existing = chatMessageService.list(
                new LambdaQueryWrapper<ChatMessageEntity>()
                        .select(ChatMessageEntity::getId, ChatMessageEntity::getMessageIndex,
                                ChatMessageEntity::getMessageType, ChatMessageEntity::getMessageJson)
                        .eq(ChatMessageEntity::getSessionId, sessionId)
                        .orderByAsc(ChatMessageEntity::getMessageIndex));
        int m = existing.size();
        int n = incoming.size();
        // 库中的 JSON 已从 MySQL JSON 列规范化，预先解析为语义树再与 incoming 比对
        List<JsonNode> existingNodes = new ArrayList<>(m);
        for (ChatMessageEntity entity : existing) {
            existingNodes.add(parseJson(entity.getMessageJson()));
        }

        // 从最长、最靠后的连续段开始匹配：优先匹配库中尾部窗口，
        // 同时兼容并发交错追加（其他请求已在库中尾部插入消息）的场景
        int matched = 0;
        search:
        for (int k = Math.min(m, n); k > 0; k--) {
            for (int dbStart = m - k; dbStart >= 0; dbStart--) {
                boolean same = true;
                for (int i = 0; i < k; i++) {
                    ChatMessageEntity db = existing.get(dbStart + i);
                    PendingMessage cur = incoming.get(i);
                    if (!Objects.equals(existingNodes.get(dbStart + i), cur.node())
                            || !Objects.equals(db.getMessageType(), cur.type())) {
                        same = false;
                        break;
                    }
                }
                if (same) {
                    matched = k;
                    break search;
                }
            }
        }
        if (matched == n) {
            // 窗口未变化，零数据库写入
            return;
        }

        int nextIndex = m == 0 ? 0 : existing.get(m - 1).getMessageIndex() + 1;
        List<ChatMessageEntity> toInsert = new ArrayList<>(n - matched);
        for (int i = matched; i < n; i++) {
            PendingMessage cur = incoming.get(i);
            ChatMessageEntity entity = new ChatMessageEntity();
            entity.setSessionId(sessionId);
            entity.setMessageIndex(nextIndex++);
            entity.setMessageType(cur.type());
            entity.setMessageJson(cur.json());
            toInsert.add(entity);
        }
        chatMessageService.saveBatch(toInsert);

        // 保留最近 MAX_STORED_MESSAGES 条，按单调递增的 messageIndex 裁剪最旧部分
        int highestIndex = nextIndex - 1;
        int cutoffIndex = highestIndex - MAX_STORED_MESSAGES + 1;
        if (cutoffIndex > 0) {
            chatMessageService.remove(new LambdaQueryWrapper<ChatMessageEntity>()
                    .eq(ChatMessageEntity::getSessionId, sessionId)
                    .lt(ChatMessageEntity::getMessageIndex, cutoffIndex));
        }
        log.debug("会话 {} 增量追加 {} 条消息（复用 {} 条，当前序号上界 {}）",
                sessionId, toInsert.size(), matched, highestIndex);
    }

    /**
     * 解析失败时退化为原始文本节点，保证比较不抛异常
     */
    private JsonNode parseJson(String json) {
        if (json == null) {
            return TextNode.valueOf("");
        }
        try {
            return JSON_MAPPER.readTree(json);
        } catch (Exception e) {
            return TextNode.valueOf(json);
        }
    }

    private record PendingMessage(String type, String json, JsonNode node) {
    }
}
