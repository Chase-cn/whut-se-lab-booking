package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.dto.CreateReservationRequest;
import com.whut.labbooking.entity.AuditLog;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.entity.ReservationBlock;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.AuditLogMapper;
import com.whut.labbooking.mapper.DeviceMapper;
import com.whut.labbooking.mapper.ReservationBlockMapper;
import com.whut.labbooking.mapper.ReservationMapper;
import com.whut.labbooking.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 预约生命周期：pending → approved → checked_in → completed，
 * 以及 rejected / cancelled / no_show 三个终止分支；
 * 所有迁移都先校验「当前状态 + 时间窗」，再落审计并通知相关人。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReservationService {

    private final ReservationMapper reservationMapper;
    private final ReservationBlockMapper blockMapper;
    private final DeviceMapper deviceMapper;
    private final UserMapper userMapper;
    private final BookingRules rules;
    private final SlotService slotService;
    private final PolicyService policyService;
    private final AuditService auditService;
    private final NotificationService notificationService;
    private final WaitlistService waitlistService;
    private final AuditLogMapper auditLogMapper;
    private final MaintenanceService maintenanceService;

    // ==================== 创建 ====================

    @Transactional
    public Reservation create(CreateReservationRequest req, User user) {
        Device device = rules.requireBookableDevice(req.getDeviceId());
        rules.validateDate(device, req.getBookDate());
        if (maintenanceService.covering(device.getId(), req.getBookDate()) != null) {
            throw BizException.conflict("该设备在维护期内，暂不可预约");
        }
        List<Integer> blocks = rules.validateBlocks(device, req.getBookDate(), req.getBlocks());
        rules.validateQuota(user, req.getBookDate(), blocks.size());
        ensureFree(device.getId(), req.getBookDate(), blocks);

        boolean needApproval = Boolean.TRUE.equals(device.getNeedApproval());
        Reservation r = new Reservation();
        r.setCode("R" + req.getBookDate().toString().replace("-", "") + "-"
                + String.format("%04d", (int) (Math.random() * 10000)));
        r.setDeviceId(device.getId());
        r.setUserId(user.getId());
        r.setBookDate(req.getBookDate());
        r.setStartTime(slotService.blockOf(blocks.get(0)).start());
        r.setEndTime(slotService.blockOf(blocks.get(blocks.size() - 1)).end());
        r.setPurpose(req.getPurpose() == null ? "" : req.getPurpose());
        r.setAttendees(req.getAttendees() == null ? 1 : Math.max(1, req.getAttendees()));
        r.setStatus(needApproval ? Reservation.STATUS_PENDING : Reservation.STATUS_APPROVED);
        r.setSource("student");
        r.setCreatedAt(LocalDateTime.now());
        r.setUpdatedAt(LocalDateTime.now());
        reservationMapper.insert(r);

        insertBlocks(r.getId(), device.getId(), req.getBookDate(), blocks);

        auditService.record("RESERVE_CREATE", "reservation", r.getId(),
                device.getName() + " " + req.getBookDate() + " " + r.getStartTime() + "-" + r.getEndTime());
        notificationService.send(user.getId(), "system", "预约已提交",
                String.format("%s %s %s-%s，%s",
                        device.getName(), req.getBookDate(), r.getStartTime(), r.getEndTime(),
                        needApproval ? "等待管理员审核" : "已自动通过"), r.getId());
        return fill(r);
    }

    // ==================== 审核 ====================

    @Transactional
    public Reservation review(Long id, boolean approved, String comment, User admin) {
        Reservation r = requireReservation(id);
        requireStatus(r, Reservation.STATUS_PENDING, "只有待审核的预约可以审核");
        r.setReviewerId(admin.getId());
        r.setReviewComment(comment == null ? "" : comment);
        r.setReviewedAt(LocalDateTime.now());
        r.setUpdatedAt(LocalDateTime.now());
        if (approved) {
            r.setStatus(Reservation.STATUS_APPROVED);
            notificationService.send(r.getUserId(), "approve", "预约审核通过",
                    "你的预约已通过审核，请按时到场签到", r.getId());
        } else {
            r.setStatus(Reservation.STATUS_REJECTED);
            blockMapper.delete(Wrappers.<ReservationBlock>lambdaQuery()
                    .eq(ReservationBlock::getReservationId, r.getId()));
            notificationService.send(r.getUserId(), "reject", "预约被驳回",
                    "驳回原因：" + (comment == null || comment.isBlank() ? "管理员未填写" : comment), r.getId());
            afterCommit(() -> waitlistService.promoteFor(r.getDeviceId(), r.getBookDate()));
        }
        reservationMapper.updateById(r);
        auditService.record(approved ? "RESERVE_APPROVE" : "RESERVE_REJECT", "reservation", id, comment);
        return fill(r);
    }

    // ==================== 签到 / 完成 ====================

    @Transactional
    public Reservation checkIn(Long id, User user) {
        Reservation r = requireOwned(id, user);
        requireStatus(r, Reservation.STATUS_APPROVED, "只有审核通过的预约可以签到");
        LocalDateTime start = LocalDateTime.of(r.getBookDate(), r.getStartTime());
        LocalDateTime end = LocalDateTime.of(r.getBookDate(), r.getEndTime());
        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(end)) {
            throw BizException.conflict("该时段已结束，无法签到");
        }
        int advance = policyService.intValue("checkin_advance_minutes", 30);
        if (now.isBefore(start.minusMinutes(advance))) {
            throw BizException.conflict("签到开放时间为开始前 " + advance + " 分钟");
        }
        r.setStatus(Reservation.STATUS_CHECKED_IN);
        r.setCheckinAt(now);
        r.setUpdatedAt(now);
        reservationMapper.updateById(r);
        auditService.record("RESERVE_CHECKIN", "reservation", id, null);
        return fill(r);
    }

    @Transactional
    public Reservation complete(Long id, User user) {
        Reservation r = requireOwned(id, user);
        requireStatus(r, Reservation.STATUS_CHECKED_IN, "只有使用中的预约可以完成");
        r.setStatus(Reservation.STATUS_COMPLETED);
        r.setUpdatedAt(LocalDateTime.now());
        reservationMapper.updateById(r);
        auditService.record("RESERVE_COMPLETE", "reservation", id, null);
        notificationService.send(r.getUserId(), "system", "使用完成",
                "预约已结束，感谢使用实验室设备", r.getId());
        return fill(r);
    }

    // ==================== 取消 ====================

    @Transactional
    public Reservation cancel(Long id, String reason, User user) {
        Reservation r = requireAccessible(id, user);
        if (!Reservation.STATUS_PENDING.equals(r.getStatus())
                && !Reservation.STATUS_APPROVED.equals(r.getStatus())) {
            throw BizException.conflict("当前状态不可取消");
        }
        if (user.getId().equals(r.getUserId()) && Reservation.STATUS_APPROVED.equals(r.getStatus())) {
            LocalDateTime start = LocalDateTime.of(r.getBookDate(), r.getStartTime());
            int notice = policyService.intValue("cancel_notice_minutes", 60);
            if (LocalDateTime.now().isAfter(start.minusMinutes(notice))) {
                throw BizException.conflict("距开始不足 " + notice + " 分钟，无法自行取消，请联系管理员");
            }
        }
        r.setStatus(Reservation.STATUS_CANCELLED);
        r.setCancelledAt(LocalDateTime.now());
        r.setCancelReason(reason == null ? "" : reason);
        r.setUpdatedAt(LocalDateTime.now());
        reservationMapper.updateById(r);
        blockMapper.delete(Wrappers.<ReservationBlock>lambdaQuery()
                .eq(ReservationBlock::getReservationId, r.getId()));

        auditService.record("RESERVE_CANCEL", "reservation", id, r.getCancelReason());
        notificationService.send(r.getUserId(), "system", "预约已取消",
                "取消原因：" + (reason == null || reason.isBlank() ? "用户取消" : reason), r.getId());
        afterCommit(() -> waitlistService.promoteFor(r.getDeviceId(), r.getBookDate()));
        return fill(r);
    }

    // ==================== 违约 ====================

    /** 超时未签到：标记违约、扣信用分、释放时段并自动匹配候补。 */
    @Transactional
    public void markNoShow(Reservation r, boolean byAdmin) {
        if (!Reservation.STATUS_APPROVED.equals(r.getStatus())) {
            return;
        }
        r.setStatus(Reservation.STATUS_NO_SHOW);
        r.setUpdatedAt(LocalDateTime.now());
        reservationMapper.updateById(r);
        blockMapper.delete(Wrappers.<ReservationBlock>lambdaQuery()
                .eq(ReservationBlock::getReservationId, r.getId()));

        User user = userMapper.selectById(r.getUserId());
        if (user != null) {
            int deduct = policyService.intValue("noshow_deduct", 10);
            int score = Math.max(0, (user.getCreditScore() == null ? 100 : user.getCreditScore()) - deduct);
            user.setCreditScore(score);
            int threshold = policyService.intValue("credit_ban_threshold", 60);
            if (score < threshold) {
                user.setStatus("banned");
            }
            userMapper.updateById(user);
            notificationService.send(user.getId(), "noshow", "预约违约提醒",
                    "你有一条预约未按时签到，信用分 -" + deduct + "，当前 " + score + " 分", r.getId());
        }
        auditService.record(byAdmin ? "RESERVE_NOSHOW_ADMIN" : "RESERVE_NOSHOW_AUTO",
                "reservation", r.getId(), r.getBookDate() + " " + r.getStartTime());
        afterCommit(() -> waitlistService.promoteFor(r.getDeviceId(), r.getBookDate()));
    }

    // ==================== 查询 ====================

    public PageResult<Reservation> pageMine(Long userId, String status, int page, int size) {
        IPage<Reservation> p = reservationMapper.selectPage(new Page<>(page, size),
                Wrappers.<Reservation>lambdaQuery()
                        .eq(Reservation::getUserId, userId)
                        .eq(status != null && !status.isBlank(), Reservation::getStatus, status)
                        .orderByDesc(Reservation::getId));
        fillList(p.getRecords());
        return PageResult.of(p);
    }

    public PageResult<Reservation> pageAll(String status, Long deviceId, LocalDate from, LocalDate to,
                                           int page, int size) {
        IPage<Reservation> p = reservationMapper.selectPage(new Page<>(page, size),
                Wrappers.<Reservation>lambdaQuery()
                        .eq(status != null && !status.isBlank(), Reservation::getStatus, status)
                        .eq(deviceId != null, Reservation::getDeviceId, deviceId)
                        .ge(from != null, Reservation::getBookDate, from)
                        .le(to != null, Reservation::getBookDate, to)
                        .orderByDesc(Reservation::getId));
        fillList(p.getRecords());
        return PageResult.of(p);
    }

    public Reservation detail(Long id, User user) {
        Reservation r = requireReservation(id);
        if (!user.isAdmin() && !Objects.equals(r.getUserId(), user.getId())) {
            throw BizException.forbidden("无权查看该预约");
        }
        return fill(r);
    }

    /** 预约全生命周期时间线：由状态字段与审计日志合并而成，供详情抽屉展示。 */
    public List<Map<String, Object>> timeline(Long id, User user) {
        Reservation r = requireAccessible(id, user);
        fill(r);
        String owner = r.getUserName() == null ? "本人" : r.getUserName();
        List<Map<String, Object>> list = new ArrayList<>();
        addEvent(list, r.getCreatedAt(), "created", "提交预约", owner,
                r.getBookDate() + " " + r.getStartTime() + "-" + r.getEndTime());
        if (r.getReviewedAt() != null) {
            boolean approved = !Reservation.STATUS_REJECTED.equals(r.getStatus());
            addEvent(list, r.getReviewedAt(), approved ? "approved" : "rejected",
                    approved ? "管理员审核通过" : "管理员驳回",
                    reviewerName(r.getReviewerId()), r.getReviewComment());
        }
        if (r.getCheckinAt() != null) {
            addEvent(list, r.getCheckinAt(), "checkin", "到场签到", owner, "开始使用设备");
        }
        if (r.getCancelledAt() != null) {
            addEvent(list, r.getCancelledAt(), "cancelled", "预约取消", owner, r.getCancelReason());
        }
        // 审计日志补充：完成、违约、申诉等异步事件
        List<AuditLog> logs = auditLogMapper.selectList(Wrappers.<AuditLog>lambdaQuery()
                .eq(AuditLog::getTargetType, "reservation")
                .eq(AuditLog::getTargetId, String.valueOf(id))
                .in(AuditLog::getAction, List.of("RESERVE_COMPLETE", "RESERVE_NOSHOW_AUTO",
                        "RESERVE_NOSHOW_ADMIN", "APPEAL_SUBMIT", "APPEAL_ACCEPT", "APPEAL_REJECT"))
                .orderByAsc(AuditLog::getId));
        for (AuditLog log : logs) {
            String type;
            String title;
            switch (log.getAction()) {
                case "RESERVE_COMPLETE" -> { type = "completed"; title = "使用完成"; }
                case "APPEAL_SUBMIT" -> { type = "appeal"; title = "提交违约申诉"; }
                case "APPEAL_ACCEPT" -> { type = "appeal"; title = "申诉被采纳，信用分已回补"; }
                case "APPEAL_REJECT" -> { type = "appeal"; title = "申诉被驳回"; }
                default -> { type = "noshow"; title = "超时未签到，判定违约"; }
            }
            addEvent(list, log.getCreatedAt(), type, title, log.getActorName(), log.getDetail());
        }
        list.sort((a, b) -> String.valueOf(a.get("time")).compareTo(String.valueOf(b.get("time"))));
        return list;
    }

    private void addEvent(List<Map<String, Object>> list, LocalDateTime time, String type,
                          String title, String actor, String detail) {
        if (time == null) {
            return;
        }
        Map<String, Object> e = new java.util.LinkedHashMap<>();
        e.put("time", time.toString().replace('T', ' '));
        e.put("type", type);
        e.put("title", title);
        e.put("actor", actor == null || actor.isBlank() ? "系统" : actor);
        e.put("detail", detail == null ? "" : detail);
        list.add(e);
    }

    private String reviewerName(Long reviewerId) {
        if (reviewerId == null) {
            return "管理员";
        }
        User u = userMapper.selectById(reviewerId);
        return u == null ? "管理员" : u.getRealName();
    }

    public Reservation fill(Reservation r) {
        Device d = deviceMapper.selectById(r.getDeviceId());
        User u = userMapper.selectById(r.getUserId());
        r.setDeviceName(d == null ? "" : d.getName());
        r.setUserName(u == null ? "" : u.getRealName());
        return r;
    }

    public void fillList(List<Reservation> list) {
        if (list.isEmpty()) {
            return;
        }
        List<Long> deviceIds = list.stream().map(Reservation::getDeviceId).distinct().toList();
        List<Long> userIds = list.stream().map(Reservation::getUserId).distinct().toList();
        Map<Long, String> deviceNames = deviceMapper.selectBatchIds(deviceIds).stream()
                .collect(Collectors.toMap(Device::getId, Device::getName));
        Map<Long, String> userNames = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getRealName));
        list.forEach(r -> {
            r.setDeviceName(deviceNames.getOrDefault(r.getDeviceId(), ""));
            r.setUserName(userNames.getOrDefault(r.getUserId(), ""));
        });
    }

    // ==================== 内部工具 ====================

    public Reservation requireReservation(Long id) {
        Reservation r = reservationMapper.selectById(id);
        if (r == null) {
            throw BizException.notFound("预约不存在");
        }
        return r;
    }

    public Reservation requireOwned(Long id, User user) {
        Reservation r = requireReservation(id);
        if (!Objects.equals(r.getUserId(), user.getId())) {
            throw BizException.forbidden("无权操作该预约");
        }
        return r;
    }

    private Reservation requireAccessible(Long id, User user) {
        Reservation r = requireReservation(id);
        if (!user.isAdmin() && !Objects.equals(r.getUserId(), user.getId())) {
            throw BizException.forbidden("无权操作该预约");
        }
        return r;
    }

    private void requireStatus(Reservation r, String expected, String message) {
        if (!expected.equals(r.getStatus())) {
            throw BizException.conflict(message + "（当前状态：" + r.getStatus() + "）");
        }
    }

    private void ensureFree(Long deviceId, LocalDate date, List<Integer> blocks) {
        List<ReservationBlock> occupied = blockMapper.selectList(Wrappers.<ReservationBlock>lambdaQuery()
                .eq(ReservationBlock::getDeviceId, deviceId)
                .eq(ReservationBlock::getBookDate, date)
                .in(ReservationBlock::getBlockIndex, blocks));
        if (!occupied.isEmpty()) {
            String labels = occupied.stream()
                    .map(b -> slotService.blockOf(b.getBlockIndex()).label())
                    .sorted()
                    .distinct()
                    .collect(Collectors.joining("、"));
            throw BizException.conflict("该时段已被占用：" + labels + "，可加入候补");
        }
    }

    private void insertBlocks(Long reservationId, Long deviceId, LocalDate date, List<Integer> blocks) {
        List<ReservationBlock> rows = new ArrayList<>(blocks.size());
        for (Integer index : blocks) {
            ReservationBlock b = new ReservationBlock();
            b.setDeviceId(deviceId);
            b.setBookDate(date);
            b.setBlockIndex(index);
            b.setReservationId(reservationId);
            rows.add(b);
        }
        rows.forEach(blockMapper::insert);
    }

    private void afterCommit(Runnable action) {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    try {
                        action.run();
                    } catch (Exception e) {
                        log.error("afterCommit action failed", e);
                    }
                }
            });
        } else {
            action.run();
        }
    }

    // ==================== 调度入口 ====================

    /** 扫描超时未签到的预约（默认签到宽限期 15 分钟）。 */
    public int sweepNoShow() {
        int grace = policyService.intValue("noshow_grace_minutes", 15);
        LocalDateTime deadline = LocalDateTime.now().minusMinutes(grace);
        List<Reservation> candidates = reservationMapper.selectList(Wrappers.<Reservation>lambdaQuery()
                .eq(Reservation::getStatus, Reservation.STATUS_APPROVED)
                .le(Reservation::getBookDate, LocalDate.now()));
        int count = 0;
        for (Reservation r : candidates) {
            LocalDateTime start = LocalDateTime.of(r.getBookDate(), r.getStartTime());
            if (deadline.isAfter(start)) {
                markNoShow(r, false);
                count++;
            }
        }
        return count;
    }

    /** 已签到但时段已过：自动置为完成。 */
    public int sweepComplete() {
        List<Reservation> candidates = reservationMapper.selectList(Wrappers.<Reservation>lambdaQuery()
                .eq(Reservation::getStatus, Reservation.STATUS_CHECKED_IN));
        int count = 0;
        for (Reservation r : candidates) {
            LocalDateTime end = LocalDateTime.of(r.getBookDate(), r.getEndTime());
            if (LocalDateTime.now().isAfter(end)) {
                r.setStatus(Reservation.STATUS_COMPLETED);
                r.setUpdatedAt(LocalDateTime.now());
                reservationMapper.updateById(r);
                count++;
            }
        }
        return count;
    }

    public Reservation fillByCode(String code) {
        Reservation r = reservationMapper.selectOne(Wrappers.<Reservation>lambdaQuery()
                .eq(Reservation::getCode, code));
        return r == null ? null : fill(r);
    }

    public LocalTime blockStart(int index) {
        return slotService.blockOf(index).start();
    }
}
