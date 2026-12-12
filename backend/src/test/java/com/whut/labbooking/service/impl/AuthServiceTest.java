package com.whut.labbooking.service.impl;

import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.Role;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.UserMapper;
import com.whut.labbooking.security.JwtService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录单测：必填校验、口令错误、封禁拦截、成功签发的资料字段、个人信息映射。
 */
class AuthServiceTest {

    private UserMapper userMapper;
    private RoleService roleService;
    private BCryptPasswordEncoder passwordEncoder;
    private JwtService jwtService;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        userMapper = org.mockito.Mockito.mock(UserMapper.class);
        roleService = org.mockito.Mockito.mock(RoleService.class);
        passwordEncoder = org.mockito.Mockito.mock(BCryptPasswordEncoder.class);
        jwtService = org.mockito.Mockito.mock(JwtService.class);
        authService = new AuthService(userMapper, roleService, passwordEncoder, jwtService);
        when(jwtService.issue(any())).thenReturn("jwt-token");
    }

    @Test
    @DisplayName("用户名或密码为空直接 400")
    void loginRequiresCredentials() {
        assertThatThrownBy(() -> authService.login(null, "x"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请输入用户名和密码");
        assertThatThrownBy(() -> authService.login("t01", null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请输入用户名和密码");
    }

    @Test
    @DisplayName("账号不存在或口令不匹配统一提示用户名或密码错误")
    void loginRejectsBadCredentials() {
        when(userMapper.selectOne(any())).thenReturn(null);
        assertThatThrownBy(() -> authService.login("ghost", "123456"))
                .isInstanceOf(BizException.class)
                .hasMessage("用户名或密码错误");

        User u = user(1L, "t01", "active");
        when(userMapper.selectOne(any())).thenReturn(u);
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(false);
        assertThatThrownBy(() -> authService.login("t01", "wrong"))
                .isInstanceOf(BizException.class)
                .hasMessage("用户名或密码错误");
    }

    @Test
    @DisplayName("封禁账号即使口令正确也拒绝登录")
    void loginRejectsBannedUser() {
        User u = user(1L, "t01", "banned");
        when(userMapper.selectOne(any())).thenReturn(u);
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);

        assertThatThrownBy(() -> authService.login("t01", "123456"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("账号已被封禁");
    }

    @Test
    @DisplayName("登录成功返回 token 与用户资料，并回填角色")
    void loginReturnsTokenAndProfile() {
        User u = user(1L, "t01", "active");
        when(userMapper.selectOne(any())).thenReturn(u);
        when(passwordEncoder.matches(anyString(), anyString())).thenReturn(true);
        when(roleService.fillRoles(u)).thenAnswer(inv -> {
            u.setRoles(List.of(Role.STUDENT));
            return u;
        });

        Map<String, Object> data = authService.login("t01", "123456");

        assertThat(data.get("token")).isEqualTo("jwt-token");
        @SuppressWarnings("unchecked")
        Map<String, Object> profile = (Map<String, Object>) data.get("user");
        assertThat(profile.get("username")).isEqualTo("t01");
        assertThat(profile.get("role")).isEqualTo("student");
        assertThat(profile.get("roles")).isEqualTo(List.of(Role.STUDENT));
        assertThat(profile.get("homePath")).isEqualTo("/devices");
        verify(roleService).fillRoles(u);
    }

    @Test
    @DisplayName("requireUser 对不存在的账号按未登录处理")
    void requireUserRejectsMissing() {
        when(userMapper.selectById(9L)).thenReturn(null);

        assertThatThrownBy(() -> authService.requireUser(9L))
                .isInstanceOf(BizException.class)
                .hasMessage("用户不存在");
    }

    @Test
    @DisplayName("管理角色 profile 标记为 admin，homePath 指向管理台")
    void profileMarksAdminHomePath() {
        User u = user(2L, "admin", "active");
        u.setRoles(List.of(Role.SYS_ADMIN));

        Map<String, Object> profile = authService.profile(u);

        assertThat(profile.get("role")).isEqualTo("admin");
        assertThat((String) profile.get("homePath")).startsWith("/admin");
        assertThat(profile.get("creditScore")).isEqualTo(100);
    }

    private User user(Long id, String username, String status) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setRealName("测试用户");
        u.setPasswordHash("$2a$10$hash");
        u.setStatus(status);
        u.setCreditScore(100);
        return u;
    }
}
