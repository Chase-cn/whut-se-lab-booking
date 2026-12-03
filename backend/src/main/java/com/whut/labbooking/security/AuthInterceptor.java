package com.whut.labbooking.security;

import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.UserMapper;
import com.whut.labbooking.service.impl.RoleService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

@Component
@RequiredArgsConstructor
public class AuthInterceptor implements HandlerInterceptor {

    private final JwtService jwtService;
    private final UserMapper userMapper;
    private final RoleService roleService;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            throw BizException.unauthorized("未登录，请先登录");
        }
        Long userId;
        try {
            userId = jwtService.parseUserId(header.substring(7));
        } catch (Exception e) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            throw BizException.unauthorized("登录已失效，请重新登录");
        }
        User user = userMapper.selectById(userId);
        if (user == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            throw BizException.unauthorized("用户不存在");
        }
        // 角色每次请求现查，管理员改完角色后对方刷新即生效
        roleService.fillRoles(user);
        UserContext.set(user);
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }
}
