package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.whut.labbooking.entity.Notification;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.mapper.NotificationMapper;
import com.whut.labbooking.mapper.ReservationMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 到场提醒：预约开始前 N 分钟（默认 30）推一条站内信；
 * 幂等由「同一条预约是否已存在 type=remind 的通知」保证，无需额外字段。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReminderService {

    private final ReservationMapper reservationMapper;
    private final NotificationMapper notificationMapper;
    private final NotificationService notificationService;
    private final PolicyService policyService;

    public int sendUpcomingReminders() {
        int before = policyService.intValue("remind_before_minutes", 30);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime limit = now.plusMinutes(before);
        List<Reservation> candidates = reservationMapper.selectList(Wrappers.<Reservation>lambdaQuery()
                .eq(Reservation::getStatus, Reservation.STATUS_APPROVED)
                .in(Reservation::getBookDate, List.of(LocalDate.now(), LocalDate.now().plusDays(1))));
        int sent = 0;
        for (Reservation r : candidates) {
            LocalDateTime start = LocalDateTime.of(r.getBookDate(), r.getStartTime());
            if (start.isBefore(now) || start.isAfter(limit)) {
                continue;
            }
            Long exists = notificationMapper.selectCount(Wrappers.<Notification>lambdaQuery()
                    .eq(Notification::getUserId, r.getUserId())
                    .eq(Notification::getType, "remind")
                    .eq(Notification::getRelatedId, r.getId()));
            if (exists != null && exists > 0) {
                continue;
            }
            notificationService.send(r.getUserId(), "remind", "预约即将开始",
                    String.format("%s 的预约将在 %d 分钟后开始（%s），请提前 15 分钟到场签到",
                            r.getBookDate(), before, r.getStartTime()), r.getId());
            sent++;
        }
        if (sent > 0) {
            log.info("reminder sent: {}", sent);
        }
        return sent;
    }
}
