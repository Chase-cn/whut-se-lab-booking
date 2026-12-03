package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.Role;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.UserMapper;
import com.whut.labbooking.security.JwtService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserMapper userMapper;
    private final RoleService roleService;
    private final BCryptPasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public Map<String, Object> login(String username, String password) {
        if (username == null || password == null) {
            throw BizException.badRequest("请输入用户名和密码");
        }
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery().eq(User::getUsername, username));
        if (user == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            throw BizException.unauthorized("用户名或密码错误");
        }
        if ("banned".equals(user.getStatus())) {
            throw BizException.forbidden("账号已被封禁，请联系管理员");
        }
        roleService.fillRoles(user);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("token", jwtService.issue(user));
        data.put("user", profile(user));
        return data;
    }

    public User requireUser(Long id) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw BizException.unauthorized("用户不存在");
        }
        return user;
    }

    public Map<String, Object> profile(User user) {
        List<String> roles = user.getRoles() == null ? List.of() : user.getRoles();
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", user.getId());
        map.put("username", user.getUsername());
        map.put("realName", user.getRealName());
        // role 保留给旧前端逻辑；roles 才是权限来源
        map.put("role", user.isAdmin() ? "admin" : "student");
        map.put("roles", roles);
        map.put("homePath", user.homePath());
        map.put("creditScore", user.getCreditScore());
        map.put("status", user.getStatus());
        return map;
    }
}
