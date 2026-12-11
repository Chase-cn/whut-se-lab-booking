package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.RepairTicket;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.DeviceMapper;
import com.whut.labbooking.mapper.RepairTicketMapper;
import com.whut.labbooking.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 报修闭环：学生上报 → 管理员受理（可顺手把设备置为维护）→ 修复后置回可用。
 */
@Service
@RequiredArgsConstructor
public class RepairService {

    private static final List<String> SEVERITIES = List.of("low", "mid", "high");
    private static final List<String> STATUSES = List.of(
            RepairTicket.REPORTED, RepairTicket.PROCESSING, RepairTicket.FIXED, RepairTicket.REJECTED);

    private final RepairTicketMapper ticketMapper;
    private final DeviceMapper deviceMapper;
    private final UserMapper userMapper;
    private final DeviceService deviceService;
    private final AuditService auditService;
    private final NotificationService notificationService;

    @Transactional
    public RepairTicket report(Long deviceId, String description, String severity, User user) {
        Device device = deviceService.detail(deviceId);
        if (description == null || description.isBlank()) {
            throw BizException.badRequest("请描述故障现象");
        }
        RepairTicket t = new RepairTicket();
        t.setDeviceId(deviceId);
        t.setUserId(user.getId());
        t.setDescription(description);
        t.setSeverity(SEVERITIES.contains(severity) ? severity : "mid");
        t.setStatus(RepairTicket.REPORTED);
        t.setCreatedAt(LocalDateTime.now());
        ticketMapper.insert(t);
        auditService.record("REPAIR_REPORT", "device", deviceId,
                device.getName() + "：" + description);
        notificationService.send(user.getId(), "repair", "报修已登记",
                device.getName() + " 的故障已提交，管理员会尽快处理", null);
        return t;
    }

    public PageResult<RepairTicket> pageMine(Long userId, int page, int size) {
        IPage<RepairTicket> p = ticketMapper.selectPage(new Page<>(page, size),
                Wrappers.<RepairTicket>lambdaQuery()
                        .eq(RepairTicket::getUserId, userId)
                        .orderByDesc(RepairTicket::getId));
        fillList(p.getRecords());
        return PageResult.of(p);
    }

    public PageResult<RepairTicket> pageAll(String status, int page, int size) {
        IPage<RepairTicket> p = ticketMapper.selectPage(new Page<>(page, size),
                Wrappers.<RepairTicket>lambdaQuery()
                        .eq(status != null && !status.isBlank(), RepairTicket::getStatus, status)
                        .orderByDesc(RepairTicket::getId));
        fillList(p.getRecords());
        return PageResult.of(p);
    }

    @Transactional
    public RepairTicket handle(Long id, String status, String comment, boolean takeDeviceOffline, User admin) {
        RepairTicket t = ticketMapper.selectById(id);
        if (t == null) {
            throw BizException.notFound("报修单不存在");
        }
        if (!STATUSES.contains(status)) {
            throw BizException.badRequest("非法状态：" + status);
        }
        t.setStatus(status);
        t.setHandlerId(admin.getId());
        t.setHandleComment(comment == null ? "" : comment);
        t.setHandledAt(LocalDateTime.now());
        ticketMapper.updateById(t);

        if (takeDeviceOffline || RepairTicket.PROCESSING.equals(status)) {
            deviceService.changeStatus(t.getDeviceId(), Device.MAINTENANCE);
        } else if (RepairTicket.FIXED.equals(status)) {
            deviceService.changeStatus(t.getDeviceId(), Device.AVAILABLE);
        }
        auditService.record("REPAIR_HANDLE", "device", t.getDeviceId(), status + "：" + (comment == null ? "" : comment));
        Device device = deviceMapper.selectById(t.getDeviceId());
        notificationService.send(t.getUserId(), "repair", "报修处理进展",
                (device == null ? "设备" : device.getName()) + " 的报修已更新为：" + statusLabel(status),
                null);
        return t;
    }

    private String statusLabel(String status) {
        return switch (status) {
            case "processing" -> "处理中（设备已暂停预约）";
            case "fixed" -> "已修复（设备恢复可用）";
            case "rejected" -> "已驳回";
            default -> "已登记";
        };
    }

    private void fillList(List<RepairTicket> list) {
        if (list.isEmpty()) {
            return;
        }
        Map<Long, String> devices = deviceMapper.selectBatchIds(
                        list.stream().map(RepairTicket::getDeviceId).distinct().toList())
                .stream().collect(Collectors.toMap(Device::getId, Device::getName));
        Map<Long, String> users = userMapper.selectBatchIds(
                        list.stream().map(RepairTicket::getUserId).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, User::getRealName));
        list.forEach(t -> {
            t.setDeviceName(devices.getOrDefault(t.getDeviceId(), ""));
            t.setUserName(users.getOrDefault(t.getUserId(), ""));
        });
    }
}
