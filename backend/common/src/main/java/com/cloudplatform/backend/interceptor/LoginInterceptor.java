package com.cloudplatform.backend.interceptor;

import com.cloudplatform.backend.common.ResultCode;
import com.cloudplatform.backend.context.LoginUserContext;
import com.cloudplatform.backend.exception.BusinessException;
import com.cloudplatform.backend.vo.LoginUserVO;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.ModelAndView;

@Slf4j
@Component
public class LoginInterceptor implements HandlerInterceptor {

    @Autowired
    private LoginUserContext loginUserContext;


    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        String authorization = request.getHeader("Authorization");
        if (authorization == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录");
        }
        //TODO:  校验token是否有效
        LoginUserVO loginUser = loginUserContext.getLoginUser(authorization);
        if (loginUser == null) {
            log.warn("当前token：{}，无效", authorization);
            throw new BusinessException(ResultCode.UNAUTHORIZED, "请先登录");
        }
        LoginUserContext.setCurrentUser(loginUser);
        return true;
    }


    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView modelAndView) throws Exception {
        HandlerInterceptor.super.postHandle(request, response, handler, modelAndView);
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {
        LoginUserContext.clear();
    }


}

