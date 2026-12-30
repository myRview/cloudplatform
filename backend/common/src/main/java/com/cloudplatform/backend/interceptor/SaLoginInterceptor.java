package com.cloudplatform.backend.interceptor;

import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.dev33.satoken.stp.StpUtil;
import com.cloudplatform.backend.cache.UserAuthInfo;
import com.cloudplatform.backend.config.RedisStpInterface;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.vo.LoginUserVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;

import java.util.Optional;

/**
 * 基于 Sa-Token 的统一登录与注解鉴权拦截器。
 *
 * <p>继承 SaInterceptor 以启用 @SaCheckLogin / @SaCheckRole / @SaCheckPermission 注解鉴权，
 * 同时把 Redis 中的用户鉴权信息写入 {@link LoginUserContext}，业务代码无需直接操作 Sa-Token API。
 */
@Component
public class SaLoginInterceptor extends SaInterceptor {

    private final RedisStpInterface redisStpInterface;

    public SaLoginInterceptor(RedisStpInterface redisStpInterface) {
        super(handler -> StpUtil.checkLogin());
        this.redisStpInterface = redisStpInterface;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // 放行浏览器跨域预检请求（正常情况下已由 CorsFilter 提前响应）
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        boolean pass = super.preHandle(request, response, handler);
        if (pass && StpUtil.isLogin()) {
            Integer userId = StpUtil.getLoginIdAsInt();
            LoginUserVO user = new LoginUserVO();
            user.setId(userId);
            user.setToken(StpUtil.getTokenValue());
            Optional<UserAuthInfo> auth = redisStpInterface.resolve(userId);
            if (auth.isPresent()) {
                UserAuthInfo info = auth.get();
                user.setUsername(info.getUsername());
                user.setRoles(info.getRoles());
                user.setPermissions(info.getPermissions());
            }
            LoginUserContext.setCurrentUser(user);
        }
        return pass;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {
        LoginUserContext.clear();
    }
}
