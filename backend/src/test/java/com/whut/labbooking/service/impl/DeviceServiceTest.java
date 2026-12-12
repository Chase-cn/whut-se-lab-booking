package com.whut.labbooking.service.impl;

import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.MaintenancePlan;
import com.whut.labbooking.entity.ReservationBlock;
import com.whut.labbooking.mapper.DeviceMapper;
import com.whut.labbooking.mapper.ReservationBlockMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 设备服务单测：详情 404、时段图（过去/维护/占用三种不可约）、新建设备默认值、非法状态。
 */
class DeviceServiceTest {

    private DeviceMapper deviceMapper;
    private ReservationBlockMapper blockMapper;
    private SlotService slotService;
    private MaintenanceService maintenanceService;
    private DeviceService deviceService;

    @BeforeEach
    void setUp() {
        deviceMapper = org.mockito.Mockito.mock(DeviceMapper.class);
        blockMapper = org.mockito.Mockito.mock(ReservationBlockMapper.class);
        slotService = org.mockito.Mockito.mock(SlotService.class);
        maintenanceService = org.mockito.Mockito.mock(MaintenanceService.class);
        deviceService = new DeviceService(deviceMapper, blockMapper, slotService, maintenanceService);
    }

    @Test
    @DisplayName("设备不存在时抛 404")
    void detailRejectsMissing() {
        when(deviceMapper.selectById(9L)).thenReturn(null);

        assertThatThrownBy(() -> deviceService.detail(9L))
                .isInstanceOf(BizException.class)
                .hasMessage("设备不存在");
    }

    @Test
    @DisplayName("时段图对占用时段标记 occupied、可用性排除占用")
    void slotMapMarksOccupied() {
        Device d = device(1L, "GPU-01", Device.AVAILABLE);
        when(deviceMapper.selectById(1L)).thenReturn(d);
        when(slotService.blockMinutes()).thenReturn(60);
        when(slotService.blocksOf(LocalDate.now().plusDays(1))).thenReturn(List.of(
                new SlotService.Block(0, LocalTime.of(8, 0), LocalTime.of(9, 0)),
                new SlotService.Block(1, LocalTime.of(9, 0), LocalTime.of(10, 0))));
        ReservationBlock used = new ReservationBlock();
        used.setBlockIndex(1);
        used.setReservationId(88L);
        when(blockMapper.selectList(any())).thenReturn(List.of(used));
        when(maintenanceService.covering(1L, LocalDate.now().plusDays(1))).thenReturn(null);

        Map<String, Object> map = deviceService.slotMap(1L, LocalDate.now().plusDays(1), 5L);

        assertThat(map.get("occupiedReservations")).isEqualTo(1);
        assertThat(map.get("maintenanceReason")).isNull();
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> slots = (List<Map<String, Object>>) map.get("slots");
        assertThat(slots).hasSize(2);
        assertThat(slots.get(0).get("occupied")).isEqualTo(false);
        assertThat(slots.get(0).get("available")).isEqualTo(true);
        assertThat(slots.get(1).get("occupied")).isEqualTo(true);
        assertThat(slots.get(1).get("available")).isEqualTo(false);
    }

    @Test
    @DisplayName("维护计划覆盖当天时所有时段不可约，并带出维护原因")
    void slotMapRespectsMaintenancePlan() {
        Device d = device(1L, "GPU-01", Device.AVAILABLE);
        when(deviceMapper.selectById(1L)).thenReturn(d);
        when(slotService.blocksOf(any())).thenReturn(List.of(
                new SlotService.Block(0, LocalTime.of(8, 0), LocalTime.of(9, 0))));
        when(blockMapper.selectList(any())).thenReturn(List.of());
        MaintenancePlan plan = new MaintenancePlan();
        plan.setReason("季度保养");
        when(maintenanceService.covering(any(), any())).thenReturn(plan);

        Map<String, Object> map = deviceService.slotMap(1L, LocalDate.now().plusDays(1), 5L);

        assertThat(map.get("maintenanceReason")).isEqualTo("季度保养");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> slots = (List<Map<String, Object>>) map.get("slots");
        assertThat(slots.get(0).get("maintenance")).isEqualTo(true);
        assertThat(slots.get(0).get("available")).isEqualTo(false);
    }

    @Test
    @DisplayName("历史日期的时段一律不可约")
    void slotMapDisablesPastDate() {
        Device d = device(1L, "GPU-01", Device.AVAILABLE);
        when(deviceMapper.selectById(1L)).thenReturn(d);
        when(slotService.blocksOf(any())).thenReturn(List.of(
                new SlotService.Block(0, LocalTime.of(8, 0), LocalTime.of(9, 0))));
        when(blockMapper.selectList(any())).thenReturn(List.of());
        when(maintenanceService.covering(any(), any())).thenReturn(null);

        Map<String, Object> map = deviceService.slotMap(1L, LocalDate.now().minusDays(3), 5L);

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> slots = (List<Map<String, Object>>) map.get("slots");
        assertThat(slots.get(0).get("available")).isEqualTo(false);
    }

    @Test
    @DisplayName("新建设备：校验编号、默认可用、默认需要审批")
    void createAppliesDefaults() {
        assertThatThrownBy(() -> deviceService.create(device(null, " ", null)))
                .isInstanceOf(BizException.class)
                .hasMessage("设备编号不能为空");

        Device d = device(99L, "NEW-01", null);
        deviceService.create(d);

        assertThat(d.getId()).isNull();
        assertThat(d.getStatus()).isEqualTo(Device.AVAILABLE);
        assertThat(d.getNeedApproval()).isTrue();
        verify(deviceMapper).insert(d);
    }

    @Test
    @DisplayName("非法设备状态变更被拒绝")
    void changeStatusRejectsUnknownValue() {
        assertThatThrownBy(() -> deviceService.changeStatus(1L, "broken"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("非法的设备状态");
    }

    private Device device(Long id, String code, String status) {
        Device d = new Device();
        d.setId(id);
        d.setCode(code);
        d.setName("设备" + code);
        d.setCategory("GPU");
        d.setStatus(status);
        return d;
    }
}
