package com.cloudplatform.backend.utils;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 敏感信息脱敏工具。
 *
 * <p>用于用户列表、接口响应与日志输出，默认对手机号、邮箱输出掩码：
 * <ul>
 *   <li>手机号：138****5678</li>
 *   <li>邮箱：a***@x.com（本地部分仅保留首字符，域名保留）</li>
 * </ul>
 * 日志场景使用 {@link #maskText(String)} 对整段文本做正则替换，
 * 覆盖 MyBatis SQL 参数与异常堆栈中可能出现的明文敏感数据。
 */
public final class MaskUtil {

    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("([A-Za-z0-9._%+-]+)@([A-Za-z0-9.-]+\\.[A-Za-z]{2,})");
    private static final Pattern PHONE_PATTERN =
            Pattern.compile("(?<!\\d)(1[3-9]\\d{9})(?!\\d)");

    private MaskUtil() {
    }

    /** 手机号脱敏：138****5678；非标准长度兜底为首字符 + *** + 尾字符 */
    public static String maskPhone(String phone) {
        if (phone == null || phone.isEmpty()) {
            return phone;
        }
        String trim = phone.trim();
        if (PHONE_PATTERN.matcher(trim).matches()) {
            return trim.substring(0, 3) + "****" + trim.substring(trim.length() - 4);
        }
        if (trim.length() <= 2) {
            return "*".repeat(trim.length());
        }
        return trim.charAt(0) + "***" + trim.charAt(trim.length() - 1);
    }

    /** 邮箱脱敏：a***@x.com（保留本地首字符与完整域名） */
    public static String maskEmail(String email) {
        if (email == null || email.isEmpty()) {
            return email;
        }
        String trim = email.trim();
        Matcher matcher = EMAIL_PATTERN.matcher(trim);
        if (matcher.matches()) {
            return maskEmailLocal(matcher.group(1)) + "@" + matcher.group(2);
        }
        return trim;
    }

    /** 对任意文本中的手机号、邮箱做掩码替换（日志脱敏入口） */
    public static String maskText(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        // 先处理邮箱，避免邮箱本地部分中的长数字先被手机号规则命中
        String masked = EMAIL_PATTERN.matcher(text).replaceAll(match ->
                maskEmailLocal(match.group(1)) + "@" + match.group(2));
        return PHONE_PATTERN.matcher(masked).replaceAll(match -> {
            String phone = match.group(1);
            return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
        });
    }

    private static String maskEmailLocal(String local) {
        if (local.isEmpty()) {
            return "***";
        }
        return local.charAt(0) + "***";
    }
}
