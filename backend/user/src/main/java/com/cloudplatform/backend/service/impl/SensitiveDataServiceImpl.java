package com.cloudplatform.backend.service.impl;

import cn.hutool.core.util.StrUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.constant.OperationLogConst;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.entity.SensitiveAccessLogEntity;
import com.cloudplatform.backend.entity.UserEntity;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.mapper.SensitiveAccessLogMapper;
import com.cloudplatform.backend.mq.RabbitMqHelper;
import com.cloudplatform.backend.mq.SensitiveAccessLogMessage;
import com.cloudplatform.backend.service.SensitiveDataService;
import com.cloudplatform.backend.service.UserService;
import com.cloudplatform.backend.utils.RequestInfoUtil;
import com.cloudplatform.backend.vo.LoginUserVO;
import com.cloudplatform.backend.vo.SensitiveAccessLogVO;
import com.cloudplatform.backend.vo.SensitivePlainVO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 敏感信息明文查看与留痕实现。
 *
 * <p>明文仅通过本服务对外返回；留痕记录只保存操作人、目标用户、字段与 IP，
 * 绝不保存明文值本身，且日志输出同样不记录明文。
 */
@Slf4j
@Service
public class SensitiveDataServiceImpl implements SensitiveDataService {

    @Autowired
    private UserService userService;

    @Autowired
    private SensitiveAccessLogMapper sensitiveAccessLogMapper;

    @Autowired
    private RabbitMqHelper rabbitMqHelper;

    @Override
    public SensitivePlainVO getPlain(Integer targetUserId) {
        LoginUserVO operator = LoginUserContext.getCurrentUser();
        if (operator == null || operator.getId() == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录");
        }
        UserEntity target = userService.getById(targetUserId);
        if (target == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        }

        List<String> fields = new ArrayList<>();
        if (StrUtil.isNotBlank(target.getPhone())) {
            fields.add("phone");
        }
        if (StrUtil.isNotBlank(target.getEmail())) {
            fields.add("email");
        }

        String clientIp = RequestInfoUtil.getClientIp();
        LocalDateTime viewedAt = LocalDateTime.now();
        String auditId = UUID.randomUUID().toString();
        SensitiveAccessLogMessage message = new SensitiveAccessLogMessage(
                auditId, operator.getId(), operator.getUsername(),
                target.getId(), target.getUsername(), String.join(",", fields),
                clientIp, RequestInfoUtil.getUserAgent(),
                viewedAt.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli());
        try {
            rabbitMqHelper.send(OperationLogConst.EXCHANGE, OperationLogConst.SENSITIVE_LOG_ROUTING_KEY,
                    message, auditId);
        } catch (Exception e) {
            // 留痕投递失败时拒绝返回明文，避免无留痕查看敏感信息
            log.error("敏感信息查看留痕消息投递失败：操作人={}，目标用户={}，留痕编号={}",
                    operator.getId(), target.getId(), auditId, e);
            throw new BusinessException(ResultCode.INTERNAL_ERROR, "查看明文留痕失败，请稍后重试");
        }

        // 只记录字段与操作人，日志中不出现任何明文敏感值
        log.info("敏感信息明文查看留痕已投递：操作人={}，目标用户={}，字段={}，IP={}，留痕编号={}",
                operator.getId(), target.getId(), message.getFields(), clientIp, auditId);

        return new SensitivePlainVO(target.getId(), target.getUsername(),
                target.getPhone(), target.getEmail(),
                auditId, operator.getId(), viewedAt);
    }

    @Override
    public IPage<SensitiveAccessLogVO> pageAccessLogs(Integer targetUserId, Integer operatorId,
                                                      long current, long size) {
        LambdaQueryWrapper<SensitiveAccessLogEntity> wrapper = new LambdaQueryWrapper<SensitiveAccessLogEntity>()
                .eq(targetUserId != null, SensitiveAccessLogEntity::getTargetUserId, targetUserId)
                .eq(operatorId != null, SensitiveAccessLogEntity::getOperatorId, operatorId)
                .orderByDesc(SensitiveAccessLogEntity::getCreateTime)
                .orderByDesc(SensitiveAccessLogEntity::getId);
        Page<SensitiveAccessLogEntity> page = sensitiveAccessLogMapper.selectPage(Page.of(current, size), wrapper);
        Page<SensitiveAccessLogVO> voPage = new Page<>();
        voPage.setCurrent(page.getCurrent());
        voPage.setSize(page.getSize());
        voPage.setTotal(page.getTotal());
        voPage.setRecords(page.getRecords().stream()
                .map(SensitiveAccessLogVO::of).collect(Collectors.toList()));
        return voPage;
    }
}
