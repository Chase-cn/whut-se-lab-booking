package com.whut.labbooking.service.impl;

import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.Role;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.entity.UserRole;
import com.whut.labbooking.mapper.RoleMapper;
import com.whut.labbooking.mapper.UserMapper;
import com.whut.labbooking.mapper.UserRoleMapper;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 角色服务单测：角色集合读取、多角色批量填充、分配时的三条保护规则（未知角色/自我降级/最后一个超管）。
 */
@MockitoSettings(strictness = Strictness.LENIENT)
class RoleServiceTest {

    private RoleMapper roleMapper;
    private UserRoleMapper userRoleMapper;
    private UserMapper userMapper;
    private AuditService auditService;
    private RoleService roleService;

    @BeforeEach
    void setUp() {
        roleMapper = org.mockito.Mockito.mock(RoleMapper.class);
        userRoleMapper = org.mockito.Mockito.mock(UserRoleMapper.class);
        userMapper = org.mockito.Mockito.mock(UserMapper.class);
        auditService = org.mockito.Mockito.mock(AuditService.class);
        roleService = new RoleService(roleMapper, userRoleMapper, userMapper, auditService);
        when(roleMapper.selectList(any())).thenReturn(List.of(
                role(Role.STUDENT), role(Role.DEVICE_ADMIN), role(Role.SYS_ADMIN)));
        when(userMapper.selectById(any())).thenReturn(user(2L));
    }

    @Test
    @DisplayName("userId 为空返回空角色集合，避免调用方空指针")
    void rolesOfNullReturnsEmpty() {
        assertThat(roleService.rolesOf((Long) null)).isEmpty();
    }

    @Test
    @DisplayName("读取单个用户的角色码")
    void rolesOfUserMapsCodes() {
        when(userRoleMapper.selectList(any())).thenReturn(List.of(
                new UserRole(2L, Role.STUDENT), new UserRole(2L, Role.DEVICE_ADMIN)));

        assertThat(roleService.rolesOf(2L)).containsExactly(Role.STUDENT, Role.DEVICE_ADMIN);
    }

    @Test
    @DisplayName("批量读取按用户分组，空集合直接返回空 map")
    void rolesOfBatchGroupsByUser() {
        assertThat(roleService.rolesOf(List.of())).isEmpty();

        when(userRoleMapper.selectList(any())).thenReturn(List.of(
                new UserRole(2L, Role.STUDENT), new UserRole(3L, Role.SYS_ADMIN), new UserRole(2L, Role.DEVICE_ADMIN)));

        Map<Long, List<String>> map = roleService.rolesOf(List.of(2L, 3L));
        assertThat(map.get(2L)).containsExactly(Role.STUDENT, Role.DEVICE_ADMIN);
        assertThat(map.get(3L)).containsExactly(Role.SYS_ADMIN);
    }

    @Test
    @DisplayName("fillRoles 给用户回填角色，null 用户直接返回")
    void fillRolesSetsCodes() {
        when(userRoleMapper.selectList(any())).thenReturn(List.of(new UserRole(2L, Role.STUDENT)));
        User u = user(2L);

        assertThat(roleService.fillRoles(u).getRoles()).containsExactly(Role.STUDENT);
        assertThat(roleService.fillRoles(null)).isNull();
    }

    @Test
    @DisplayName("分配未知角色被 400 拒绝")
    void assignRejectsUnknownRole() {
        assertThatThrownBy(() -> roleService.assign(user(1L), 2L, List.of("SUPER_USER")))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未知角色");
    }

    @Test
    @DisplayName("管理员不能移除自己的 SYS_ADMIN")
    void assignRejectsSelfDemote() {
        assertThatThrownBy(() -> roleService.assign(user(1L), 1L, List.of(Role.STUDENT)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不能移除自己的系统管理员角色");
    }

    @Test
    @DisplayName("移除最后一个系统管理员被 400 拒绝")
    void assignRejectsRemovingLastSysAdmin() {
        when(userRoleMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> roleService.assign(user(1L), 2L, List.of(Role.STUDENT)))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("至少需要保留一名系统管理员");
    }

    @Test
    @DisplayName("正常分配：去重、去空白、转大写，覆盖式写入并记审计")
    void assignNormalizesAndRewrites() {
        when(userRoleMapper.selectCount(any())).thenReturn(1L);
        when(userRoleMapper.selectList(any())).thenReturn(List.of(new UserRole(2L, Role.STUDENT)));

        List<String> result = roleService.assign(user(1L), 2L,
                java.util.Arrays.asList(" student ", "DEVICE_ADMIN", "STUDENT", "  ", null));

        assertThat(result).containsExactly(Role.STUDENT, Role.DEVICE_ADMIN);
        verify(userRoleMapper).delete(any());
        ArgumentCaptor<UserRole> captor = ArgumentCaptor.forClass(UserRole.class);
        verify(userRoleMapper, times(2)).insert(captor.capture());
        assertThat(captor.getAllValues()).extracting(UserRole::getRoleCode)
                .containsExactly(Role.STUDENT, Role.DEVICE_ADMIN);
        verify(auditService).record(eq("USER_ROLES"), eq("user"), eq(2L), any());
    }

    @Test
    @DisplayName("种子写入已存在的角色不重复插入")
    void seedSkipsExistingRole() {
        when(userRoleMapper.selectCount(any())).thenReturn(1L, 0L, 1L);

        roleService.seed(2L, Role.STUDENT, Role.DEVICE_ADMIN, Role.SYS_ADMIN);

        verify(userRoleMapper, times(1)).insert(any(UserRole.class));
        verify(userRoleMapper, never()).delete(any());
    }

    private Role role(String code) {
        Role r = new Role();
        r.setCode(code);
        return r;
    }

    private User user(Long id) {
        User u = new User();
        u.setId(id);
        u.setRealName("用户" + id);
        return u;
    }
}
