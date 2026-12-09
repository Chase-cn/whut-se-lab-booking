package com.whut.labbooking.job;

import com.whut.labbooking.service.impl.ReminderService;
import com.whut.labbooking.service.impl.ReservationService;
import com.whut.labbooking.service.impl.WaitlistService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * 定时补偿：违约扫描、自动完成、候补重试。
 * 与请求链路解耦——即使没人操作，系统也会自己把状态推到正确的位置。
 */
@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.scheduler.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulerJob {

    private final ReservationService reservationService;
    private final WaitlistService waitlistService;
    private final ReminderService reminderService;

    @Scheduled(fixedDelayString = "${app.scheduler.tick-millis:60000}")
    public void tick() {
        try {
            int noShow = reservationService.sweepNoShow();
            int completed = reservationService.sweepComplete();
            int retried = waitlistService.retryPending();
            int reminded = reminderService.sendUpcomingReminders();
            if (noShow + completed + retried + reminded > 0) {
                log.info("scheduler tick: noShow={}, completed={}, waitlistRetry={}, reminded={}",
                        noShow, completed, retried, reminded);
            }
        } catch (Exception e) {
            log.error("scheduler tick failed", e);
        }
    }
}
