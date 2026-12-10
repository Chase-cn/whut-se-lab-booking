package com.whut.labbooking.security;

import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.User;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 读取 {@link RequireRole}，当前账号不具备任一指定角色时返回 403。
 * 在 AuthInterceptor 之后执行，因此 UserContext 中一定已有用户。
 */
@Component
public class RoleInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod()) || !(handler instanceof HandlerMethod method)) {
            return true;
        }
        RequireRole ann = method.getMethodAnnotation(RequireRole.class);
        if (ann == null) {
            ann = method.getBeanType().getAnnotation(RequireRole.class);
        }
        if (ann == null) {
            return true;
        }
        User user = UserContext.get();
        for (String role : ann.value()) {
            if (user.hasRole(role)) {
                return true;
            }
        }
        throw BizException.forbidden("当前账号无权访问该功能（需要" + String.join("或", ann.value()) + "角色）");
    }
}
