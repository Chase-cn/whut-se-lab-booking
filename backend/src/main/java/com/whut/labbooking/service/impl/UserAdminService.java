package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class UserAdminService {

    private final UserMapper userMapper;
    private final RoleService roleService;
    private final AuditService auditService;

    public PageResult<User> page(String keyword, int page, int size) {
        LambdaQueryWrapper<User> w = Wrappers.<User>lambdaQuery().orderByAsc(User::getId);
        if (keyword != null && !keyword.isBlank()) {
            // 账号与管理页面都能搜：学号/用户名 或 姓名 命中即可
            w.and(q -> q.like(User::getUsername, keyword).or().like(User::getRealName, keyword));
        }
        IPage<User> p = userMapper.selectPage(new Page<>(page, size), w);
        List<User> rows = p.getRecords();
        Map<Long, List<String>> roles = roleService.rolesOf(rows.stream().map(User::getId).toList());
        rows.forEach(u -> u.setRoles(roles.getOrDefault(u.getId(), List.of())));
        return PageResult.of(p);
    }

    /** 解除 / 施加封禁：信用分不足自动封禁后，管理员可手动恢复。 */
    public void changeStatus(Long id, String status) {
        if (!"active".equals(status) && !"banned".equals(status)) {
            throw BizException.badRequest("状态只能是 active / banned");
        }
        User user = userMapper.selectById(id);
        if (user == null) {
            throw BizException.notFound("用户不存在");
        }
        String before = user.getStatus();
        user.setStatus(status);
        userMapper.updateById(user);
        auditService.record("USER_STATUS", "user", id, before + " → " + status);
    }

    public void adjustCredit(Long id, int delta) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw BizException.notFound("用户不存在");
        }
        int before = user.getCreditScore() == null ? 100 : user.getCreditScore();
        int after = Math.max(0, Math.min(100, before + delta));
        user.setCreditScore(after);
        userMapper.updateById(user);
        auditService.record("USER_CREDIT", "user", id, before + " → " + after);
    }
}
