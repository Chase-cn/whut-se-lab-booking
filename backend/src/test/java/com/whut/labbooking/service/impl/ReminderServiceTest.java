package com.whut.labbooking.service.impl;

import com.whut.labbooking.entity.Notification;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.mapper.NotificationMapper;
import com.whut.labbooking.mapper.ReservationMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 到场提醒单测：窗口内发送、窗口外跳过、已提醒去重。
 */
@MockitoSettings(strictness = Strictness.LENIENT)
class ReminderServiceTest {

    private ReservationMapper reservationMapper;
    private NotificationMapper notificationMapper;
    private NotificationService notificationService;
    private PolicyService policyService;
    private ReminderService reminderService;

    @BeforeEach
    void setUp() {
        reservationMapper = org.mockito.Mockito.mock(ReservationMapper.class);
        notificationMapper = org.mockito.Mockito.mock(NotificationMapper.class);
        notificationService = org.mockito.Mockito.mock(NotificationService.class);
        policyService = org.mockito.Mockito.mock(PolicyService.class);
        reminderService = new ReminderService(reservationMapper, notificationMapper, notificationService, policyService);
        when(policyService.intValue(eq("remind_before_minutes"), anyInt())).thenReturn(30);
    }

    @Test
    @DisplayName("30 分钟内开始的预约发送一条提醒")
    void sendsForUpcomingReservation() {
        Reservation r = reservation(10L, LocalTime.now().plusMinutes(10));
        when(reservationMapper.selectList(any())).thenReturn(List.of(r));
        when(notificationMapper.selectCount(any())).thenReturn(0L);

        assertThat(reminderService.sendUpcomingReminders()).isEqualTo(1);
        verify(notificationService).send(eq(1L), eq("remind"), eq("预约即将开始"), anyString(), eq(10L));
    }

    @Test
    @DisplayName("已开始的预约不再提醒")
    void skipsPastReservation() {
        Reservation r = reservation(11L, LocalTime.now().minusMinutes(30));
        when(reservationMapper.selectList(any())).thenReturn(List.of(r));

        assertThat(reminderService.sendUpcomingReminders()).isZero();
        verify(notificationService, never()).send(anyLong(), anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    @DisplayName("超出提前量的预约不提醒（默认 30 分钟）")
    void skipsBeyondWindow() {
        Reservation r = reservation(12L, LocalTime.now().plusMinutes(120));
        when(reservationMapper.selectList(any())).thenReturn(List.of(r));

        assertThat(reminderService.sendUpcomingReminders()).isZero();
    }

    @Test
    @DisplayName("同一条预约已提醒过则跳过，保证幂等")
    void skipsAlreadyReminded() {
        Reservation r = reservation(13L, LocalTime.now().plusMinutes(5));
        when(reservationMapper.selectList(any())).thenReturn(List.of(r));
        when(notificationMapper.selectCount(any())).thenReturn(1L);

        assertThat(reminderService.sendUpcomingReminders()).isZero();
        verify(notificationService, never()).send(anyLong(), anyString(), anyString(), anyString(), anyLong());
    }

    @Test
    @DisplayName("多条候选中只为窗口内且未提醒的发送")
    void mixesCandidatesInOneRun() {
        Reservation soon = reservation(21L, LocalTime.now().plusMinutes(5));
        Reservation far = reservation(22L, LocalTime.now().plusMinutes(90));
        when(reservationMapper.selectList(any())).thenReturn(List.of(soon, far));
        when(notificationMapper.selectCount(any())).thenReturn(0L);

        assertThat(reminderService.sendUpcomingReminders()).isEqualTo(1);
        verify(notificationService, times(1)).send(anyLong(), eq("remind"), anyString(), anyString(), anyLong());
    }

    private Reservation reservation(Long id, LocalTime start) {
        Reservation r = new Reservation();
        r.setId(id);
        r.setUserId(1L);
        r.setStatus(Reservation.STATUS_APPROVED);
        r.setBookDate(LocalDate.now());
        r.setStartTime(start);
        return r;
    }
}
