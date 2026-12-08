package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.entity.Appeal;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.AppealMapper;
import com.whut.labbooking.mapper.ReservationMapper;
import com.whut.labbooking.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 申诉闭环：提交（限本人、限违约记录、一条预约只可申诉一次）→ 管理员裁定 → 回补信用分。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AppealService {

    private final AppealMapper appealMapper;
    private final ReservationMapper reservationMapper;
    private final UserMapper userMapper;
    private final ReservationService reservationService;
    private final PolicyService policyService;
    private final AuditService auditService;
    private final NotificationService notificationService;

    @Transactional
    public Appeal submit(Long reservationId, String reason, User user) {
        Reservation r = reservationService.requireOwned(reservationId, user);
        if (!Reservation.STATUS_NO_SHOW.equals(r.getStatus())) {
            throw BizException.conflict("只有被判定违约的预约可以申诉");
        }
        if (reason == null || reason.isBlank()) {
            throw BizException.badRequest("请填写申诉理由");
        }
        Long exists = appealMapper.selectCount(Wrappers.<Appeal>lambdaQuery()
                .eq(Appeal::getReservationId, reservationId));
        if (exists != null && exists > 0) {
            throw BizException.conflict("该预约已提交过申诉，请等待处理");
        }
        Appeal a = new Appeal();
        a.setReservationId(reservationId);
        a.setUserId(user.getId());
        a.setReason(reason);
        a.setStatus("pending");
        a.setCreatedAt(LocalDateTime.now());
        appealMapper.insert(a);
        auditService.record("APPEAL_SUBMIT", "reservation", reservationId, reason);
        notificationService.send(user.getId(), "system", "申诉已提交",
                "管理员将在 1 个工作日内处理，结果会通过站内信通知", reservationId);
        return a;
    }

    public PageResult<Appeal> pageMine(Long userId, int page, int size) {
        IPage<Appeal> p = appealMapper.selectPage(new Page<>(page, size),
                Wrappers.<Appeal>lambdaQuery().eq(Appeal::getUserId, userId).orderByDesc(Appeal::getId));
        fillList(p.getRecords());
        return PageResult.of(p);
    }

    public PageResult<Appeal> pageAll(String status, int page, int size) {
        IPage<Appeal> p = appealMapper.selectPage(new Page<>(page, size),
                Wrappers.<Appeal>lambdaQuery()
                        .eq(status != null && !status.isBlank(), Appeal::getStatus, status)
                        .orderByDesc(Appeal::getId));
        fillList(p.getRecords());
        return PageResult.of(p);
    }

    @Transactional
    public Appeal handle(Long id, boolean accepted, String comment, User admin) {
        Appeal a = appealMapper.selectById(id);
        if (a == null) {
            throw BizException.notFound("申诉不存在");
        }
        if (!"pending".equals(a.getStatus())) {
            throw BizException.conflict("该申诉已处理");
        }
        a.setStatus(accepted ? "accepted" : "rejected");
        a.setHandlerId(admin.getId());
        a.setHandleComment(comment == null ? "" : comment);
        a.setHandledAt(LocalDateTime.now());
        appealMapper.updateById(a);

        if (accepted) {
            restoreCredit(a.getUserId());
            restoreReservation(a.getReservationId(), comment);
            auditService.record("APPEAL_ACCEPT", "reservation", a.getReservationId(), comment);
            notificationService.send(a.getUserId(), "appeal", "申诉已通过",
                    "信用分已回补" + (comment == null || comment.isBlank() ? "" : "，说明：" + comment),
                    a.getReservationId());
        } else {
            auditService.record("APPEAL_REJECT", "reservation", a.getReservationId(), comment);
            notificationService.send(a.getUserId(), "appeal", "申诉被驳回",
                    "驳回原因：" + (comment == null || comment.isBlank() ? "管理员未填写" : comment),
                    a.getReservationId());
        }
        return a;
    }

    /** 采纳申诉：把违约扣掉的分数加回来，低于阈值被封禁的账号同步解封。 */
    private void restoreCredit(Long userId) {        User u = userMapper.selectById(userId);
        if (u == null) {
            return;
        }
        int back = policyService.intValue("noshow_deduct", 10);
        int score = Math.min(100, (u.getCreditScore() == null ? 100 : u.getCreditScore()) + back);
        u.setCreditScore(score);
        int threshold = policyService.intValue("credit_ban_threshold", 60);
        if (score >= threshold && "banned".equals(u.getStatus())) {
            u.setStatus("active");
        }
        userMapper.updateById(u);
    }

    /** 采纳申诉后，把该预约从“违约”改为“已取消（申诉撤销）”，避免历史记录里长期挂着违约。 */
    private void restoreReservation(Long reservationId, String comment) {
        Reservation r = reservationMapper.selectById(reservationId);
        if (r == null || !Reservation.STATUS_NO_SHOW.equals(r.getStatus())) {
            return;
        }
        r.setStatus(Reservation.STATUS_CANCELLED);
        r.setCancelReason("违约申诉采纳" + (comment == null || comment.isBlank() ? "" : "：" + comment));
        r.setUpdatedAt(LocalDateTime.now());
        reservationMapper.updateById(r);
    }

    private void fillList(List<Appeal> list) {
        if (list.isEmpty()) {
            return;
        }
        List<Long> reservationIds = list.stream().map(Appeal::getReservationId).distinct().toList();
        List<Long> userIds = list.stream().map(Appeal::getUserId).distinct().toList();
        Map<Long, Reservation> reservations = reservationMapper.selectBatchIds(reservationIds).stream()
                .collect(Collectors.toMap(Reservation::getId, r -> r));
        Map<Long, String> userNames = userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(User::getId, User::getRealName));
        for (Appeal a : list) {
            Reservation r = reservations.get(a.getReservationId());
            a.setReservationCode(r == null ? "" : r.getCode());
            a.setUserName(userNames.getOrDefault(a.getUserId(), ""));
            if (r != null) {
                a.setDeviceName(reservationService.fill(r).getDeviceName());
            }
        }
    }

    public Appeal detail(Long id, User user) {
        Appeal a = appealMapper.selectById(id);
        if (a == null) {
            throw BizException.notFound("申诉不存在");
        }
        if (!user.isAdmin() && !Objects.equals(a.getUserId(), user.getId())) {
            throw BizException.forbidden("无权查看该申诉");
        }
        return a;
    }
}
