package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.whut.labbooking.common.BizException;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.DeviceMapper;
import com.whut.labbooking.mapper.ReservationMapper;
import com.whut.labbooking.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/**
 * 预约规则校验（策略驱动）：把散落各处的 if 收成一套可解释的规则，
 * 后续加规则（如设备分级、时段限制）只需改这里 + policy 表。
 */
@Component
@RequiredArgsConstructor
public class BookingRules {

    private final DeviceMapper deviceMapper;
    private final UserMapper userMapper;
    private final ReservationMapper reservationMapper;
    private final SlotService slotService;
    private final PolicyService policyService;

    public Device requireBookableDevice(Long deviceId) {
        Device device = deviceMapper.selectById(deviceId);
        if (device == null) {
            throw BizException.notFound("设备不存在");
        }
        if (!Device.AVAILABLE.equals(device.getStatus())) {
            String text = Device.MAINTENANCE.equals(device.getStatus()) ? "维护中" : "已停用";
            throw BizException.conflict("设备当前" + text + "，暂不可预约");
        }
        return device;
    }

    public void validateDate(Device device, LocalDate date) {
        if (date == null) {
            throw BizException.badRequest("请选择预约日期");
        }
        LocalDate today = LocalDate.now();
        if (date.isBefore(today)) {
            throw BizException.badRequest("不能预约过去的日期");
        }
        int advance = device.getAdvanceDays() == null ? 7 : device.getAdvanceDays();
        if (date.isAfter(today.plusDays(advance))) {
            throw BizException.badRequest("该设备最多提前 " + advance + " 天预约");
        }
    }

    /** 校验时段：合法、不重复、连续、不超过设备单次时长、不晚于最小提前量。 */
    public List<Integer> validateBlocks(Device device, LocalDate date, List<Integer> blocks) {
        slotService.validate(blocks);
        List<Integer> sorted = blocks.stream().distinct().sorted(Comparator.naturalOrder()).toList();
        if (sorted.size() != blocks.size()) {
            throw BizException.badRequest("时段不能重复选择");
        }
        for (int i = 1; i < sorted.size(); i++) {
            if (sorted.get(i) != sorted.get(i - 1) + 1) {
                throw BizException.badRequest("请选择连续的时段");
            }
        }
        int minutes = sorted.size() * slotService.blockMinutes();
        int maxMin = device.getMaxDurationMin() == null ? 240 : device.getMaxDurationMin();
        if (minutes > maxMin) {
            throw BizException.badRequest("该设备单次最多预约 " + maxMin / 60 + " 小时");
        }
        if (date.equals(LocalDate.now())) {
            int lead = policyService.intValue("min_lead_minutes", 30);
            LocalDateTime start = slotService.startOf(date, sorted.get(0));
            if (start.isBefore(LocalDateTime.now().plusMinutes(lead))) {
                throw BizException.badRequest("请至少提前 " + lead + " 分钟预约");
            }
        }
        return sorted;
    }

    /** 用户维度：信用分、封禁状态、当日额度、同时在约上限。 */
    public void validateQuota(User user, LocalDate date, int blocks) {
        User fresh = userMapper.selectById(user.getId());
        if (fresh == null) {
            throw BizException.unauthorized("用户不存在");
        }
        if (!"active".equals(fresh.getStatus())) {
            throw BizException.forbidden("账号已被限制预约，请联系管理员");
        }
        int threshold = policyService.intValue("credit_ban_threshold", 60);
        if (fresh.getCreditScore() != null && fresh.getCreditScore() < threshold) {
            throw BizException.forbidden("信用分低于 " + threshold + "，暂不能预约");
        }
        int dayLimit = policyService.intValue("max_blocks_per_day", 8);
        int usedToday = blocksOnDate(user.getId(), date);
        if (usedToday + blocks > dayLimit) {
            throw BizException.badRequest("当日时段额度不足（已用 " + usedToday + "/" + dayLimit + "）");
        }
        long active = reservationMapper.selectCount(Wrappers.<Reservation>lambdaQuery()
                .eq(Reservation::getUserId, user.getId())
                .in(Reservation::getStatus, Reservation.STATUS_PENDING, Reservation.STATUS_APPROVED, Reservation.STATUS_CHECKED_IN));
        int activeLimit = policyService.intValue("max_active_reservations", 5);
        if (active >= activeLimit) {
            throw BizException.badRequest("同时进行的预约不能超过 " + activeLimit + " 条，请先完成或取消");
        }
    }

    /** 用户当天已占用的块数（按有效预约的时长折算）。 */
    public int blocksOnDate(Long userId, LocalDate date) {
        List<Reservation> list = reservationMapper.selectList(Wrappers.<Reservation>lambdaQuery()
                .eq(Reservation::getUserId, userId)
                .eq(Reservation::getBookDate, date)
                .in(Reservation::getStatus, Reservation.STATUS_PENDING, Reservation.STATUS_APPROVED, Reservation.STATUS_CHECKED_IN));
        int sum = 0;
        for (Reservation r : list) {
            if (r.getStartTime() != null && r.getEndTime() != null) {
                sum += (int) (Duration.between(r.getStartTime(), r.getEndTime()).toMinutes() / slotService.blockMinutes());
            }
        }
        return sum;
    }
}
