package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.UserMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 用户管理单测：列表回填角色、状态校验与审计、信用分上下限收敛。
 */
@MockitoSettings(strictness = Strictness.LENIENT)
class UserAdminServiceTest {

    private UserMapper userMapper;
    private RoleService roleService;
    private AuditService auditService;
    private UserAdminService userAdminService;

    @BeforeEach
    void setUp() {
        userMapper = org.mockito.Mockito.mock(UserMapper.class);
        roleService = org.mockito.Mockito.mock(RoleService.class);
        auditService = org.mockito.Mockito.mock(AuditService.class);
        userAdminService = new UserAdminService(userMapper, roleService, auditService);
    }

    @Test
    @DisplayName("用户列表为每行回填角色，缺省为空集合")
    void pageFillsRoles() {
        Page<User> page = new Page<>(1, 10);
        page.setRecords(List.of(user(1L, "t01", 100), user(2L, "t02", 80)));
        page.setTotal(2);
        doReturn(page).when(userMapper).selectPage(any(), any());
        doReturn(Map.of(1L, List.of("STUDENT")))
                .when(roleService).rolesOf(org.mockito.ArgumentMatchers.<java.util.Collection<Long>>any());

        PageResult<User> result = userAdminService.page("t0", 1, 10);

        assertThat(result.getTotal()).isEqualTo(2);
        assertThat(result.getRecords().get(0).getRoles()).containsExactly("STUDENT");
        assertThat(result.getRecords().get(1).getRoles()).isEmpty();
    }

    @Test
    @DisplayName("状态只能是 active / banned")
    void changeStatusValidatesValues() {
        assertThatThrownBy(() -> userAdminService.changeStatus(1L, "frozen"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("active / banned");
    }

    @Test
    @DisplayName("用户不存在时 404")
    void changeStatusRejectsMissingUser() {
        when(userMapper.selectById(1L)).thenReturn(null);

        assertThatThrownBy(() -> userAdminService.changeStatus(1L, "banned"))
                .isInstanceOf(BizException.class)
                .hasMessage("用户不存在");
    }

    @Test
    @DisplayName("封禁落库并记录 before → after 审计")
    void changeStatusWritesAudit() {
        User u = user(3L, "t03", 100);
        u.setStatus("active");
        when(userMapper.selectById(3L)).thenReturn(u);

        userAdminService.changeStatus(3L, "banned");

        verify(userMapper).updateById(u);
        assertThat(u.getStatus()).isEqualTo("banned");
        verify(auditService).record(eq("USER_STATUS"), eq("user"), eq(3L), contains("active → banned"));
    }

    @Test
    @DisplayName("扣分不会低于 0")
    void adjustCreditClampsAtZero() {
        User u = user(4L, "t04", 10);
        when(userMapper.selectById(4L)).thenReturn(u);

        userAdminService.adjustCredit(4L, -50);

        assertThat(u.getCreditScore()).isZero();
        verify(auditService).record(eq("USER_CREDIT"), eq("user"), eq(4L), contains("10 → 0"));
    }

    @Test
    @DisplayName("加分不会超过 100")
    void adjustCreditClampsAtHundred() {
        User u = user(5L, "t05", 95);
        when(userMapper.selectById(5L)).thenReturn(u);

        userAdminService.adjustCredit(5L, 30);

        assertThat(u.getCreditScore()).isEqualTo(100);
    }

    @Test
    @DisplayName("信用分为 null 时按 100 起算")
    void adjustCreditTreatsNullAsHundred() {
        User u = user(6L, "t06", 100);
        u.setCreditScore(null);
        when(userMapper.selectById(6L)).thenReturn(u);

        userAdminService.adjustCredit(6L, -10);

        assertThat(u.getCreditScore()).isEqualTo(90);
    }

    @Test
    @DisplayName("调整不存在的用户返回 404")
    void adjustCreditRejectsMissingUser() {
        when(userMapper.selectById(9L)).thenReturn(null);

        assertThatThrownBy(() -> userAdminService.adjustCredit(9L, 5))
                .isInstanceOf(BizException.class)
                .hasMessage("用户不存在");
    }

    private User user(Long id, String username, int credit) {
        User u = new User();
        u.setId(id);
        u.setUsername(username);
        u.setRealName("用户" + id);
        u.setCreditScore(credit);
        u.setStatus("active");
        return u;
    }
}
