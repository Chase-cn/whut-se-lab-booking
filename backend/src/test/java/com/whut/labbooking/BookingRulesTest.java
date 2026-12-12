package com.whut.labbooking;

import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.DeviceMapper;
import com.whut.labbooking.mapper.ReservationMapper;
import com.whut.labbooking.mapper.UserMapper;
import com.whut.labbooking.service.impl.BookingRules;
import com.whut.labbooking.service.impl.PolicyService;
import com.whut.labbooking.service.impl.SlotService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 预约规则单测：设备状态、日期边界、时段连续性、用户额度。
 * 依赖用 Mockito 打桩，不连数据库，保证 CI 里可秒级执行。
 */
class BookingRulesTest {

    private DeviceMapper deviceMapper;
    private UserMapper userMapper;
    private ReservationMapper reservationMapper;
    private PolicyService policyService;
    private BookingRules rules;
    private SlotService slots;

    private Device device;

    @BeforeEach
    void setUp() {
        deviceMapper = mock(DeviceMapper.class);
        userMapper = mock(UserMapper.class);
        reservationMapper = mock(ReservationMapper.class);
        policyService = mock(PolicyService.class);
        slots = new SlotService(30, 8, 22);
        rules = new BookingRules(deviceMapper, userMapper, reservationMapper, slots, policyService);

        device = new Device();
        device.setId(1L);
        device.setName("GPU 服务器");
        device.setStatus(Device.AVAILABLE);
        device.setAdvanceDays(7);
        device.setMaxDurationMin(120);
        when(deviceMapper.selectById(1L)).thenReturn(device);
        when(policyService.intValue(anyString(), any(Integer.class))).thenAnswer(inv -> inv.getArgument(1));
        when(reservationMapper.selectCount(any())).thenReturn(0L);
        when(reservationMapper.selectList(any())).thenReturn(List.of());
    }

    private User user(int credit, String status) {
        User u = new User();
        u.setId(9L);
        u.setCreditScore(credit);
        u.setStatus(status);
        return u;
    }

    @Test
    @DisplayName("设备不存在 404、维护中 409、停用 409")
    void requireBookableDevice() {
        assertThrows(BizException.class, () -> rules.requireBookableDevice(404L));

        device.setStatus(Device.MAINTENANCE);
        BizException m = assertThrows(BizException.class, () -> rules.requireBookableDevice(1L));
        assertEquals(409, m.getCode());
        assertTrue(m.getMessage().contains("维护中"));

        device.setStatus(Device.DISABLED);
        BizException d = assertThrows(BizException.class, () -> rules.requireBookableDevice(1L));
        assertTrue(d.getMessage().contains("已停用"));
    }

    @Test
    @DisplayName("日期：过去拒绝、超出可提前天数拒绝、当天通过")
    void validateDate() {
        LocalDate today = LocalDate.now();
        BizException past = assertThrows(BizException.class, () -> rules.validateDate(device, today.minusDays(1)));
        assertTrue(past.getMessage().contains("过去"));

        BizException far = assertThrows(BizException.class, () -> rules.validateDate(device, today.plusDays(8)));
        assertTrue(far.getMessage().contains("最多提前"));

        assertThrows(BizException.class, () -> rules.validateDate(device, null));
        assertDoesNotThrow(() -> rules.validateDate(device, today.plusDays(7)));
    }

    @Test
    @DisplayName("时段：不连续拒绝、重复拒绝、超时长拒绝")
    void validateBlocks() {
        LocalDate d = LocalDate.now().plusDays(1);
        BizException gap = assertThrows(BizException.class, () -> rules.validateBlocks(device, d, List.of(0, 2)));
        assertTrue(gap.getMessage().contains("连续"));

        BizException dup = assertThrows(BizException.class, () -> rules.validateBlocks(device, d, List.of(0, 0)));
        assertTrue(dup.getMessage().contains("重复"));

        // 设备单次上限 120 分钟 = 4 块，选 5 块应被拒
        BizException tooLong = assertThrows(BizException.class, () -> rules.validateBlocks(device, d, List.of(0, 1, 2, 3, 4)));
        assertTrue(tooLong.getMessage().contains("最多预约"));

        assertEquals(List.of(0, 1), rules.validateBlocks(device, d, List.of(1, 0)));
    }

    @Test
    @DisplayName("额度：停用账号 403、信用分过低 403")
    void validateQuota() {
        LocalDate d = LocalDate.now().plusDays(1);

        User disabled = user(100, "disabled");
        when(userMapper.selectById(9L)).thenReturn(disabled);
        BizException err = assertThrows(BizException.class, () -> rules.validateQuota(disabled, d, 1));
        assertEquals(403, err.getCode());

        User low = user(50, "active");
        when(userMapper.selectById(9L)).thenReturn(low);
        BizException lowCredit = assertThrows(BizException.class, () -> rules.validateQuota(low, d, 1));
        assertTrue(lowCredit.getMessage().contains("信用分"));
    }

    @Test
    @DisplayName("额度：正常用户通过")
    void validateQuotaOk() {
        User u = user(100, "active");
        when(userMapper.selectById(9L)).thenReturn(u);
        assertDoesNotThrow(() -> rules.validateQuota(u, LocalDate.now().plusDays(1), 1));
    }

    @Test
    @DisplayName("额度：当日已用满 8 块，再约被拒（400 且提示已用/上限）")
    void validateQuotaDailyLimit() {
        User u = user(100, "active");
        when(userMapper.selectById(9L)).thenReturn(u);
        Reservation used = new Reservation();
        used.setStartTime(LocalTime.of(8, 0));
        used.setEndTime(LocalTime.of(12, 0));
        when(reservationMapper.selectList(any())).thenReturn(List.of(used));

        BizException e = assertThrows(BizException.class,
                () -> rules.validateQuota(u, LocalDate.now().plusDays(1), 1));
        assertTrue(e.getMessage().contains("额度不足"));
        assertEquals(400, e.getCode());
    }

    @Test
    @DisplayName("额度：进行中预约达上限被拒（400）")
    void validateQuotaActiveLimit() {
        User u = user(100, "active");
        when(userMapper.selectById(9L)).thenReturn(u);
        when(reservationMapper.selectCount(any())).thenReturn(5L);

        BizException e = assertThrows(BizException.class,
                () -> rules.validateQuota(u, LocalDate.now().plusDays(1), 1));
        assertTrue(e.getMessage().contains("同时进行的预约"));
    }
}
