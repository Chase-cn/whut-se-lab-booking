package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.MaintenancePlan;
import com.whut.labbooking.mapper.DeviceMapper;
import com.whut.labbooking.mapper.MaintenancePlanMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 维护计划：管理员为设备登记一段维护期，期间时段图显示「维护中」且不可预约。
 */
@Service
@RequiredArgsConstructor
public class MaintenanceService {

    private final MaintenancePlanMapper planMapper;
    private final DeviceMapper deviceMapper;
    private final AuditService auditService;

    @Transactional
    public MaintenancePlan create(Long deviceId, LocalDate start, LocalDate end, String reason, Long adminId) {
        Device device = deviceMapper.selectById(deviceId);
        if (device == null) {
            throw BizException.notFound("设备不存在");
        }
        if (start == null || end == null) {
            throw BizException.badRequest("请选择维护起止日期");
        }
        if (end.isBefore(start)) {
            throw BizException.badRequest("结束日期不能早于开始日期");
        }
        if (reason == null || reason.isBlank()) {
            throw BizException.badRequest("请填写维护原因");
        }
        MaintenancePlan p = new MaintenancePlan();
        p.setDeviceId(deviceId);
        p.setStartDate(start);
        p.setEndDate(end);
        p.setReason(reason);
        p.setCreatedBy(adminId);
        p.setCreatedAt(LocalDateTime.now());
        planMapper.insert(p);
        auditService.record("MAINTENANCE_CREATE", "device", deviceId,
                device.getName() + " " + start + "~" + end + "：" + reason);
        return p;
    }

    public List<MaintenancePlan> list(Long deviceId) {
        List<MaintenancePlan> rows = planMapper.selectList(Wrappers.<MaintenancePlan>lambdaQuery()
                .eq(deviceId != null, MaintenancePlan::getDeviceId, deviceId)
                .ge(MaintenancePlan::getEndDate, LocalDate.now().minusDays(7))
                .orderByDesc(MaintenancePlan::getId));
        if (!rows.isEmpty()) {
            Map<Long, String> names = deviceMapper.selectBatchIds(
                            rows.stream().map(MaintenancePlan::getDeviceId).distinct().toList())
                    .stream().collect(Collectors.toMap(Device::getId, Device::getName));
            rows.forEach(p -> p.setDeviceName(names.getOrDefault(p.getDeviceId(), "")));
        }
        return rows;
    }

    @Transactional
    public void remove(Long id) {
        MaintenancePlan p = planMapper.selectById(id);
        if (p == null) {
            throw BizException.notFound("维护计划不存在");
        }
        planMapper.deleteById(id);
        auditService.record("MAINTENANCE_REMOVE", "device", p.getDeviceId(),
                p.getStartDate() + "~" + p.getEndDate());
    }

    /** 该设备在指定日期是否处于维护期。 */
    public MaintenancePlan covering(Long deviceId, LocalDate date) {
        return planMapper.selectOne(Wrappers.<MaintenancePlan>lambdaQuery()
                .eq(MaintenancePlan::getDeviceId, deviceId)
                .le(MaintenancePlan::getStartDate, date)
                .ge(MaintenancePlan::getEndDate, date)
                .last("LIMIT 1"));
    }
}
