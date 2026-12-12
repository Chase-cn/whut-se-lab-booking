package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.entity.Notification;
import com.whut.labbooking.mapper.NotificationMapper;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 站内信单测：发送落未读、分页包装、已读校验越权、全部已读批量更新。
 */
@MockitoSettings(strictness = Strictness.LENIENT)
class NotificationServiceTest {

    private NotificationMapper notificationMapper;
    private NotificationService notificationService;

    @BeforeEach
    void setUp() {
        notificationMapper = org.mockito.Mockito.mock(NotificationMapper.class);
        notificationService = new NotificationService(notificationMapper);
    }

    @Test
    @DisplayName("发送通知默认未读，并带上业务关联 id")
    void sendWritesUnreadNotification() {
        notificationService.send(7L, "approve", "预约通过", "GPU-01 已通过审核", 42L);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationMapper).insert(captor.capture());
        Notification saved = captor.getValue();
        assertThat(saved.getUserId()).isEqualTo(7L);
        assertThat(saved.getType()).isEqualTo("approve");
        assertThat(saved.getTitle()).isEqualTo("预约通过");
        assertThat(saved.getRelatedId()).isEqualTo(42L);
        assertThat(saved.getIsRead()).isFalse();
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    @DisplayName("分页结果透传 total 与记录")
    void pageWrapsTotal() {
        Page<Notification> page = new Page<>(2, 5);
        page.setRecords(List.of(new Notification()));
        page.setTotal(11);
        doReturn(page).when(notificationMapper).selectPage(any(), any());

        PageResult<Notification> result = notificationService.page(7L, 2, 5);

        assertThat(result.getTotal()).isEqualTo(11);
        assertThat(result.getRecords()).hasSize(1);
        assertThat(result.getPage()).isEqualTo(2);
        assertThat(result.getSize()).isEqualTo(5);
    }

    @Test
    @DisplayName("未读数直接返回统计值")
    void unreadCountReturnsMapperValue() {
        when(notificationMapper.selectCount(any())).thenReturn(3L);
        assertThat(notificationService.unreadCount(7L)).isEqualTo(3L);
    }

    @Test
    @DisplayName("通知不存在或不属于本人时按 404 拒绝")
    void markReadRejectsMissingOrForeign() {
        when(notificationMapper.selectById(1L)).thenReturn(null);
        assertThatThrownBy(() -> notificationService.markRead(7L, 1L))
                .isInstanceOf(BizException.class)
                .hasMessage("通知不存在");

        Notification other = new Notification();
        other.setId(2L);
        other.setUserId(9L);
        when(notificationMapper.selectById(2L)).thenReturn(other);
        assertThatThrownBy(() -> notificationService.markRead(7L, 2L))
                .isInstanceOf(BizException.class)
                .hasMessage("通知不存在");
    }

    @Test
    @DisplayName("本人通知置为已读并落库")
    void markReadUpdatesOwnNotification() {
        Notification mine = new Notification();
        mine.setId(3L);
        mine.setUserId(7L);
        mine.setIsRead(false);
        when(notificationMapper.selectById(3L)).thenReturn(mine);

        notificationService.markRead(7L, 3L);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationMapper).updateById(captor.capture());
        assertThat(captor.getValue().getIsRead()).isTrue();
    }

    @Test
    @DisplayName("全部已读按用户批量更新")
    void markAllReadBatchesUpdate() {
        notificationService.markAllRead(7L);

        ArgumentCaptor<Notification> captor = ArgumentCaptor.forClass(Notification.class);
        verify(notificationMapper).update(captor.capture(), any());
        assertThat(captor.getValue().getIsRead()).isTrue();
    }

    private Notification note(Long id, Long userId) {
        Notification n = new Notification();
        n.setId(id);
        n.setUserId(userId);
        n.setIsRead(false);
        return n;
    }
}
