package com.cloudplatform.backend.context;

import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONUtil;
import com.cloudplatform.backend.vo.LoginUserVO;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 当前请求的登录用户上下文。
 *
 * <p>由登录拦截器在请求进入时写入、请求结束时清理，业务代码通过静态方法读取，
 * 不要在异步线程中直接使用；如需跨线程传递，请先获取对象再显式传参。
 */
@Component
public class LoginUserContext {

    private static final String LOGIN_USER_PREFIX = "login_user_";

    private static final Long EXPIRE_TIME = 60 * 60 * 24 * 7L;

    /** 当前请求关联的登录用户，由拦截器写入、请求结束时清理 */
    private static final ThreadLocal<LoginUserVO> CURRENT_USER = new ThreadLocal<>();

    @Autowired
    private StringRedisTemplate redisTemplate;

    /** 写入当前请求的登录用户（由 LoginInterceptor 调用） */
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

    /**
     * 生成token
     *
     * @param userId
     * @param username
     * @return
     */
    public LoginUserVO generateToken(Integer userId, String username) {

        //TODO：生成token并设置在redis中
        String token = IdUtil.simpleUUID();
        LoginUserVO loginUser = new LoginUserVO();
        loginUser.setId(userId);
        loginUser.setUsername(username);
        loginUser.setToken(token);
        redisTemplate.opsForValue().set(LOGIN_USER_PREFIX + token, JSONUtil.toJsonStr(loginUser), EXPIRE_TIME, TimeUnit.SECONDS);
        return loginUser;
    }


    public void refreshToken(String token) {
        //TODO：刷新token
        String userJson = redisTemplate.opsForValue().get(LOGIN_USER_PREFIX + token);
        if (StrUtil.isNotBlank(userJson)) {
            redisTemplate.expire(LOGIN_USER_PREFIX + token, EXPIRE_TIME, TimeUnit.SECONDS);
        }
    }

    /**
     * Token 不存在、已过期或已登出时返回 null
     */
    public LoginUserVO getLoginUser(String token) {
        //TODO：从redis中获取token
        String userJson = redisTemplate.opsForValue().get(LOGIN_USER_PREFIX + token);
        if (StrUtil.isNotBlank(userJson)) {
            return JSONUtil.toBean(userJson, LoginUserVO.class);
        }
        return null;
    }

    /**
     * 删除当前 Token，使登出立即生效
     */
    public void removeToken(String token) {
        //TODO: 删除token
        redisTemplate.delete(LOGIN_USER_PREFIX + token);
    }

}
