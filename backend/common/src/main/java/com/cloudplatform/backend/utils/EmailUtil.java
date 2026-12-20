package com.cloudplatform.backend.utils;

import java.util.regex.Pattern;

public class EmailUtil {

    /**
     * 邮箱正则：
     * 允许字母、数字、下划线、点、加号、减号作为本地部分；
     * 域名部分允许字母、数字、减号，顶级域名至少 2 位字母
     */
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");


    /**
     * 校验邮箱是否合格
     *
     * @param email 邮箱
     * @return true 表示合格，false 表示不合格
     */
    public static boolean isValidEmail(String email) {
        if (email == null) {
            return false;
        }
        String trimmed = email.trim();
        return EMAIL_PATTERN.matcher(trimmed).matches();
    }


    /**
     * 校验邮箱，不合格时抛出 IllegalArgumentException
     *
     * @param email 邮箱
     * @return 去除首尾空白后的邮箱
     */
    public static String requireValidEmail(String email) {
        if (!isValidEmail(email)) {
            throw new IllegalArgumentException("邮箱格式不正确: " + email);
        }
        return email.trim();
    }
}
