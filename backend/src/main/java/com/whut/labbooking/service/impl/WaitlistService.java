package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.entity.Waitlist;
import com.whut.labbooking.mapper.DeviceMapper;
import com.whut.labbooking.mapper.UserMapper;
import com.whut.labbooking.mapper.WaitlistMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 候补队列：满了先排队；一旦有人取消/违约，按先来后到自动补位并通知，
 * 把“等空位”从人工盯屏变成系统动作。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WaitlistService {

    private final WaitlistMapper waitlistMapper;
    private final DeviceMapper deviceMapper;
    private final UserMapper userMapper;
    private final SlotService slotService;
    private final BookingRules rules;
    private final BookingCreator bookingCreator;
    private final NotificationService notificationService;
    private final AuditService auditService;

    @Transactional
    public Waitlist join(Long userId, Long deviceId, LocalDate date, List<Integer> blocks,
                         String purpose, int attendees) {
        Device device = rules.requireBookableDevice(deviceId);
        rules.validateDate(device, date);
        List<Integer> sorted = rules.validateBlocks(device, date, blocks);

        long dup = waitlistMapper.selectCount(Wrappers.<Waitlist>lambdaQuery()
                .eq(Waitlist::getUserId, userId)
                .eq(Waitlist::getDeviceId, deviceId)
                .eq(Waitlist::getBookDate, date)
                .eq(Waitlist::getStatus, "waiting"));
        if (dup > 0) {
            throw BizException.conflict("你已在候补队列中，请勿重复提交");
        }

        Waitlist w = new Waitlist();
        w.setDeviceId(deviceId);
        w.setUserId(userId);
        w.setBookDate(date);
        w.setStartTime(slotService.blockOf(sorted.get(0)).start());
        w.setEndTime(slotService.blockOf(sorted.get(sorted.size() - 1)).end());
        w.setPurpose(purpose == null ? "" : purpose);
        w.setAttendees(Math.max(1, attendees));
        w.setStatus("waiting");
        w.setCreatedAt(LocalDateTime.now());
        waitlistMapper.insert(w);

        auditService.record("WAITLIST_JOIN", "waitlist", w.getId(),
                device.getName() + " " + date + " " + w.getStartTime() + "-" + w.getEndTime());
        notificationService.send(userId, "system", "已加入候补",
                "有位置释放时会第一时间通知你，请留意消息", null);
        return w;
    }

    @Transactional
    public void leave(Long id, User user) {
        Waitlist w = waitlistMapper.selectById(id);
        if (w == null) {
            throw BizException.notFound("候补记录不存在");
        }
        if (!Objects.equals(w.getUserId(), user.getId())) {
            throw BizException.forbidden("无权操作该候补");
        }
        if (!"waiting".equals(w.getStatus())) {
            throw BizException.conflict("该候补已结束，无法退出");
        }
        w.setStatus("cancelled");
        waitlistMapper.updateById(w);
        auditService.record("WAITLIST_LEAVE", "waitlist", id, null);
    }

    public PageResult<Waitlist> pageMine(Long userId, int page, int size) {
        IPage<Waitlist> p = waitlistMapper.selectPage(new Page<>(page, size),
                Wrappers.<Waitlist>lambdaQuery()
                        .eq(Waitlist::getUserId, userId)
                        .orderByDesc(Waitlist::getId));
        fillDeviceName(p.getRecords());
        return PageResult.of(p);
    }

    /** 某设备某天有空位释放时调用：按时间先后尝试补位，成功一条即停止。 */
    public void promoteFor(Long deviceId, LocalDate date) {
        List<Waitlist> candidates = waitlistMapper.selectList(Wrappers.<Waitlist>lambdaQuery()
                .eq(Waitlist::getDeviceId, deviceId)
                .eq(Waitlist::getBookDate, date)
                .eq(Waitlist::getStatus, "waiting")
                .orderByAsc(Waitlist::getId));
        if (candidates.isEmpty()) {
            return;
        }
        Device device = deviceMapper.selectById(deviceId);
        if (device == null) {
            return;
        }
        for (Waitlist w : candidates) {
            User user = userMapper.selectById(w.getUserId());
            if (user == null || !"active".equals(user.getStatus())) {
                continue;
            }
            List<Integer> blocks = blocksOf(w);
            String status = Boolean.TRUE.equals(device.getNeedApproval())
                    ? Reservation.STATUS_PENDING : Reservation.STATUS_APPROVED;
            try {
                Reservation created = bookingCreator.create(w.getUserId(), device, date, blocks,
                        w.getPurpose(), w.getAttendees(), "waitlist", status);
                w.setStatus("promoted");
                w.setReservationId(created.getId());
                waitlistMapper.updateById(w);
                notificationService.send(w.getUserId(), "promote", "候补补位成功",
                        String.format("%s %s %s-%s 已为你自动预约（单号 %s），如不需要请及时取消",
                                device.getName(), date, w.getStartTime(), w.getEndTime(), created.getCode()),
                        created.getId());
                auditService.record("WAITLIST_PROMOTE", "waitlist", w.getId(),
                        "→ reservation#" + created.getId());
                return;
            } catch (DuplicateKeyException e) {
                log.info("waitlist promote skip: device={}, date={}, waitlist={}", deviceId, date, w.getId());
            }
        }
    }

    /** 定时兜底：对仍处于 waiting 的记录重试补位，防止 afterCommit 丢失。 */
    public int retryPending() {
        List<Waitlist> waiting = waitlistMapper.selectList(Wrappers.<Waitlist>lambdaQuery()
                .eq(Waitlist::getStatus, "waiting")
                .ge(Waitlist::getBookDate, LocalDate.now()));
        Map<String, List<Waitlist>> grouped = waiting.stream()
                .collect(Collectors.groupingBy(w -> w.getDeviceId() + "#" + w.getBookDate()));
        grouped.forEach((key, list) -> {
            Waitlist first = list.get(0);
            try {
                promoteFor(first.getDeviceId(), first.getBookDate());
            } catch (Exception e) {
                log.warn("waitlist retry failed: {}", key, e);
            }
        });
        return grouped.size();
    }

    private List<Integer> blocksOf(Waitlist w) {
        int start = slotService.indexOf(w.getStartTime());
        int end = slotService.indexOf(w.getEndTime()) - 1;
        List<Integer> blocks = new ArrayList<>();
        for (int i = start; i <= end; i++) {
            blocks.add(i);
        }
        return blocks;
    }

    private void fillDeviceName(List<Waitlist> list) {
        if (list.isEmpty()) {
            return;
        }
        Map<Long, String> names = deviceMapper.selectBatchIds(
                        list.stream().map(Waitlist::getDeviceId).distinct().toList())
                .stream().collect(Collectors.toMap(Device::getId, Device::getName));
        list.forEach(w -> w.setDeviceName(names.getOrDefault(w.getDeviceId(), "")));
    }
}
