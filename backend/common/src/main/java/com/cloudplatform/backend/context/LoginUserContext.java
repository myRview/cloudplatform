package com.cloudplatform.backend.context;

import com.cloudplatform.backend.vo.LoginUserVO;

/**
 * 当前请求的登录用户上下文。
 *
 * <p>由 Sa-Token 拦截器在请求进入时根据 Sa-Token 会话写入、请求结束时清理，
 * 业务代码通过静态方法读取，不要在异步线程中直接使用；如需跨线程传递，请先获取对象再显式传参。
 */
public final class LoginUserContext {

    private static final ThreadLocal<LoginUserVO> CURRENT_USER = new ThreadLocal<>();

    private LoginUserContext() {
    }

    /** 写入当前请求的登录用户（由 SaLoginInterceptor 调用） */
    public static void setCurrentUser(LoginUserVO loginUser) {
        CURRENT_USER.set(loginUser);
    }

    /** 获取当前请求的登录用户；未登录返回 null */
    public static LoginUserVO getCurrentUser() {
        return CURRENT_USER.get();
    }

    /** 清理当前请求的登录用户，避免线程复用导致串号与内存泄漏 */
    public static void clear() {
        CURRENT_USER.remove();
    }
}
