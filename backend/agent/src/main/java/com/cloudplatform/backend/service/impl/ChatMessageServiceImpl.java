package com.cloudplatform.backend.service.impl;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.cloudplatform.backend.entity.ChatMessageEntity;
import com.cloudplatform.backend.mapper.ChatMessageMapper;
import com.cloudplatform.backend.service.ChatMessageService;
import org.springframework.stereotype.Service;

@Service
public class ChatMessageServiceImpl extends ServiceImpl<ChatMessageMapper, ChatMessageEntity> implements ChatMessageService {
}
