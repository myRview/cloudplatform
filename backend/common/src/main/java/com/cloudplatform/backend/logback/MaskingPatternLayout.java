package com.cloudplatform.backend.logback;

import ch.qos.logback.classic.PatternLayout;
import ch.qos.logback.classic.spi.ILoggingEvent;
import com.cloudplatform.backend.utils.MaskUtil;

/**
 * Logback 日志布局：在标准 pattern 输出后统一对整行文本做敏感信息掩码。
 *
 * <p>放在 common 模块并由 logback-spring.xml 引用，user / agent / gateway 三个服务自动生效，
 * 覆盖业务日志、MyBatis SLF4J SQL 日志以及异常堆栈中的手机号与邮箱。
 */
public class MaskingPatternLayout extends PatternLayout {

    @Override
    public String doLayout(ILoggingEvent event) {
        return MaskUtil.maskText(super.doLayout(event));
    }
}
