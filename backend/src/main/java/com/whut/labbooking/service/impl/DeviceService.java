package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.MaintenancePlan;
import com.whut.labbooking.entity.ReservationBlock;
import com.whut.labbooking.mapper.DeviceMapper;
import com.whut.labbooking.mapper.ReservationBlockMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class DeviceService {

    private final DeviceMapper deviceMapper;
    private final ReservationBlockMapper blockMapper;
    private final SlotService slotService;
    private final MaintenanceService maintenanceService;

    public PageResult<Device> page(String keyword, String category, int page, int size) {
        IPage<Device> p = deviceMapper.selectPage(new Page<>(page, size),
                Wrappers.<Device>lambdaQuery()
                        .like(keyword != null && !keyword.isBlank(), Device::getName, keyword)
                        .eq(category != null && !category.isBlank(), Device::getCategory, category)
                        .orderByAsc(Device::getId));
        return PageResult.of(p);
    }

    public List<String> categories() {
        return deviceMapper.selectList(Wrappers.<Device>lambdaQuery().select(Device::getCategory))
                .stream().map(Device::getCategory).distinct().sorted().toList();
    }

    public Device detail(Long id) {
        Device d = deviceMapper.selectById(id);
        if (d == null) {
            throw BizException.notFound("设备不存在");
        }
        return d;
    }

    /** 某天时段图：空闲 / 已占用 / 我的，供预约面板直接渲染。 */
    public Map<String, Object> slotMap(Long deviceId, LocalDate date, Long currentUserId) {
        Device device = detail(deviceId);
        List<ReservationBlock> occupied = blockMapper.selectList(Wrappers.<ReservationBlock>lambdaQuery()
                .eq(ReservationBlock::getDeviceId, deviceId)
                .eq(ReservationBlock::getBookDate, date));
        Set<Integer> occupiedIndexes = occupied.stream()
                .map(ReservationBlock::getBlockIndex).collect(Collectors.toSet());
        Set<Long> occupiedReservationIds = occupied.stream()
                .map(ReservationBlock::getReservationId).collect(Collectors.toSet());

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("device", device);
        result.put("date", date);
        result.put("blockMinutes", slotService.blockMinutes());
        List<Map<String, Object>> slots = new ArrayList<>();
        boolean past = date.isBefore(LocalDate.now());
        MaintenancePlan plan = maintenanceService.covering(deviceId, date);
        boolean maintain = plan != null || Device.MAINTENANCE.equals(device.getStatus());
        for (SlotService.Block block : slotService.blocksOf(date)) {
            Map<String, Object> item = new HashMap<>();
            item.put("index", block.index());
            item.put("label", block.label());
            item.put("start", block.start().toString());
            item.put("end", block.end().toString());
            boolean taken = occupiedIndexes.contains(block.index());
            item.put("available", !taken && !past && !maintain);
            item.put("occupied", taken);
            item.put("maintenance", maintain);
            slots.add(item);
        }
        result.put("maintenanceReason", plan == null ? null : plan.getReason());
        result.put("slots", slots);
        result.put("occupiedReservations", occupiedReservationIds.size());
        return result;
    }

    public Device create(Device device) {
        if (device.getCode() == null || device.getCode().isBlank()) {
            throw BizException.badRequest("设备编号不能为空");
        }
        device.setId(null);
        device.setStatus(device.getStatus() == null ? Device.AVAILABLE : device.getStatus());
        device.setNeedApproval(device.getNeedApproval() == null || device.getNeedApproval());
        deviceMapper.insert(device);
        return device;
    }

    public Device update(Device device) {
        detail(device.getId());
        deviceMapper.updateById(device);
        return deviceMapper.selectById(device.getId());
    }

    public void changeStatus(Long id, String status) {
        if (!List.of(Device.AVAILABLE, Device.MAINTENANCE, Device.DISABLED).contains(status)) {
            throw BizException.badRequest("非法的设备状态：" + status);
        }
        Device d = detail(id);
        d.setStatus(status);
        deviceMapper.updateById(d);
    }
}
