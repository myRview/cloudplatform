package com.cloudplatform.backend.mq;

import com.cloudplatform.backend.constant.VerifyCodeConst;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 验证码发送消息体（JSON 序列化投递至 {@code verify.code.queue}）。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class VerifyCodeMessage {

    /**
     * 接收目标：手机号或邮箱
     */
    private String target;

    /**
     * 类型
     */
    private VerifyCodeConst.CodeType type;

    /**
     * 请求发起时间戳（毫秒），便于消费端排查延迟
     */
    private Long requestTime;
}
