package com.whut.labbooking.service.impl;

import com.whut.labbooking.entity.AuditLog;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.AuditLogMapper;
import com.whut.labbooking.security.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;

/**
 * 审计单测：无登录态记 system、有登录态记操作人、落库失败不影响主业务。
 */
@MockitoSettings(strictness = Strictness.LENIENT)
class AuditServiceTest {

    private AuditLogMapper auditLogMapper;
    private AuditService auditService;

    @BeforeEach
    void setUp() {
        auditLogMapper = org.mockito.Mockito.mock(AuditLogMapper.class);
        auditService = new AuditService(auditLogMapper);
        UserContext.clear();
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    @DisplayName("系统任务无登录态时 actor 记 system、targetId 为空")
    void recordWithSystemActor() {
        auditService.record("JOB_REMIND", "system", null, null);

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(captor.capture());
        AuditLog row = captor.getValue();
        assertThat(row.getActorName()).isEqualTo("system");
        assertThat(row.getActorId()).isNull();
        assertThat(row.getTargetId()).isNull();
        assertThat(row.getDetail()).isEmpty();
    }

    @Test
    @DisplayName("有登录态时记录操作人 id/姓名与目标主键")
    void recordWithUserActor() {
        User u = new User();
        u.setId(5L);
        u.setRealName("闻照宇");
        UserContext.set(u);

        auditService.record("USER_ROLES", "user", 12L, "STUDENT → SYS_ADMIN");

        ArgumentCaptor<AuditLog> captor = ArgumentCaptor.forClass(AuditLog.class);
        verify(auditLogMapper).insert(captor.capture());
        AuditLog row = captor.getValue();
        assertThat(row.getActorId()).isEqualTo(5L);
        assertThat(row.getActorName()).isEqualTo("闻照宇");
        assertThat(row.getTargetId()).isEqualTo("12");
        assertThat(row.getDetail()).isEqualTo("STUDENT → SYS_ADMIN");
        assertThat(row.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("审计落库异常被吞掉，不影响主业务")
    void recordSwallowsPersistFailure() {
        doThrow(new RuntimeException("db down")).when(auditLogMapper).insert(any(AuditLog.class));

        assertThatCode(() -> auditService.record("DEVICE_STATUS", "device", 3L, "active → maintenance"))
                .doesNotThrowAnyException();
    }
}
