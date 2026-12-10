package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.Role;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.entity.UserRole;
import com.whut.labbooking.mapper.RoleMapper;
import com.whut.labbooking.mapper.UserMapper;
import com.whut.labbooking.mapper.UserRoleMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 角色字典与用户角色分配。
 * <p>
 * 角色决定前端能看到哪些菜单：STUDENT 进学生区，DEVICE_ADMIN / SYS_ADMIN 进管理台，
 * 一个账号可以同时持有多个角色，前端取并集展示。
 */
@Service
@RequiredArgsConstructor
public class RoleService {

    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final UserMapper userMapper;
    private final AuditService auditService;

    public List<Role> all() {
        return roleMapper.selectList(Wrappers.<Role>lambdaQuery().orderByAsc(Role::getSort));
    }

    public List<String> rolesOf(Long userId) {
        if (userId == null) {
            return Collections.emptyList();
        }
        return userRoleMapper.selectList(Wrappers.<UserRole>lambdaQuery()
                        .eq(UserRole::getUserId, userId))
                .stream().map(UserRole::getRoleCode).toList();
    }

    public Map<Long, List<String>> rolesOf(Collection<Long> userIds) {
        Map<Long, List<String>> map = new HashMap<>();
        if (userIds == null || userIds.isEmpty()) {
            return map;
        }
        for (UserRole ur : userRoleMapper.selectList(Wrappers.<UserRole>lambdaQuery()
                .in(UserRole::getUserId, userIds))) {
            map.computeIfAbsent(ur.getUserId(), k -> new ArrayList<>()).add(ur.getRoleCode());
        }
        return map;
    }

    /** 填充 User.roles，供列表、登录、拦截器复用 */
    public User fillRoles(User user) {
        if (user != null) {
            user.setRoles(rolesOf(user.getId()));
        }
        return user;
    }

    /**
     * 覆盖式设置用户角色。
     * 两条保护：不能移除自己的 SYS_ADMIN；系统中至少保留一个 SYS_ADMIN。
     */
    @Transactional
    public List<String> assign(User operator, Long targetId, List<String> codes) {
        User target = userMapper.selectById(targetId);
        if (target == null) {
            throw BizException.notFound("用户不存在");
        }
        Set<String> wanted = normalize(codes);
        Set<String> existingRoles = new LinkedHashSet<>(all().stream().map(Role::getCode).toList());
        for (String code : wanted) {
            if (!existingRoles.contains(code)) {
                throw BizException.badRequest("未知角色：" + code);
            }
        }
        if (operator != null && operator.getId().equals(targetId) && !wanted.contains(Role.SYS_ADMIN)) {
            throw BizException.badRequest("不能移除自己的系统管理员角色，请让其他管理员操作");
        }
        if (!wanted.contains(Role.SYS_ADMIN)) {
            long remain = userRoleMapper.selectCount(Wrappers.<UserRole>lambdaQuery()
                    .eq(UserRole::getRoleCode, Role.SYS_ADMIN)
                    .ne(UserRole::getUserId, targetId));
            if (remain == 0) {
                throw BizException.badRequest("系统至少需要保留一名系统管理员");
            }
        }

        List<String> before = rolesOf(targetId);
        userRoleMapper.delete(Wrappers.<UserRole>lambdaQuery().eq(UserRole::getUserId, targetId));
        for (String code : wanted) {
            userRoleMapper.insert(new UserRole(targetId, code));
        }
        auditService.record("USER_ROLES", "user", targetId, before + " → " + wanted);
        return new ArrayList<>(wanted);
    }

    /** 种子数据用：直接写入，不做校验 */
    public void seed(Long userId, String... codes) {
        for (String code : codes) {
            if (userRoleMapper.selectCount(Wrappers.<UserRole>lambdaQuery()
                    .eq(UserRole::getUserId, userId).eq(UserRole::getRoleCode, code)) == 0) {
                userRoleMapper.insert(new UserRole(userId, code));
            }
        }
    }

    public void seedDictionary() {
        role(Role.STUDENT, "学生", "设备发现、预约、通知、候补与申诉", 1);
        role(Role.DEVICE_ADMIN, "设备管理员", "预约审批、设备台账、报修、维护、申诉与统计", 2);
        role(Role.SYS_ADMIN, "系统管理员", "用户与角色、业务策略、审计日志及全部管理权限", 3);
    }

    private void role(String code, String name, String description, int sort) {
        if (roleMapper.selectById(code) != null) {
            return;
        }
        Role r = new Role();
        r.setCode(code);
        r.setName(name);
        r.setDescription(description);
        r.setSort(sort);
        roleMapper.insert(r);
    }

    private Set<String> normalize(List<String> codes) {
        Set<String> set = new LinkedHashSet<>();
        if (codes == null) {
            return set;
        }
        for (String code : codes) {
            if (code != null && !code.isBlank()) {
                set.add(code.trim().toUpperCase());
            }
        }
        return set;
    }
}
