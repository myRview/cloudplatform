package com.cloudplatform.backend.interceptor;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import com.cloudplatform.backend.config.SaTokenConst;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.vo.LoginUserVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.util.List;

/**
 * 基于 Sa-Token 的统一登录与注解鉴权拦截器。
 *
 * <p>继承 SaInterceptor 以启用 @SaCheckLogin / @SaCheckRole / @SaCheckPermission 注解鉴权，
 * 同时把当前登录用户写入 {@link LoginUserContext}，业务代码无需直接操作 Sa-Token API。
 */
public class SaLoginInterceptor extends SaInterceptor {

    public SaLoginInterceptor() {
        super(handler -> StpUtil.checkLogin());
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 放行浏览器跨域预检请求（正常情况下已由 CorsFilter 提前响应）
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        boolean pass = super.preHandle(request, response, handler);
        if (pass && StpUtil.isLogin()) {
            LoginUserVO user = new LoginUserVO();
            user.setId(StpUtil.getLoginIdAsInt());
            user.setToken(StpUtil.getTokenValue());
            Object username = StpUtil.getSession().get(SaTokenConst.SESSION_USERNAME);
            user.setUsername(username == null ? null : username.toString());
            Object roles = StpUtil.getSession().get(SaTokenConst.SESSION_ROLES);
            if (roles instanceof List<?> list) {
                user.setRoles(list.stream().map(String::valueOf).toList());
            }
            user.setPermissions(StpUtil.getPermissionList());
            LoginUserContext.setCurrentUser(user);
        }
        return pass;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {
        LoginUserContext.clear();
    }
}
