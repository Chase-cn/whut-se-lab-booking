package com.whut.labbooking.security;

import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 当前请求的登录用户（由拦截器写入，请求结束清理）。
 */
@Component
@RequiredArgsConstructor
public class UserContext {

    private static final ThreadLocal<User> HOLDER = new ThreadLocal<>();

    public static void set(User user) {
        HOLDER.set(user);
    }

    public static void clear() {
        HOLDER.remove();
    }

    public static User get() {
        User user = HOLDER.get();
        if (user == null) {
            throw BizException.unauthorized("未登录或登录已过期");
        }
        return user;
    }

    public static User getOrNull() {
        return HOLDER.get();
    }

    /** 任一管理角色：设备管理员或系统管理员 */
    public static void requireAdmin() {
        if (!get().isAdmin()) {
            throw BizException.forbidden("需要管理员权限");
        }
    }

    public static void requireRole(String role) {
        if (!get().hasRole(role)) {
            throw BizException.forbidden("需要 " + role + " 权限");
        }
    }
}
