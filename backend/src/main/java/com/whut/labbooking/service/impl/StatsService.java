package com.whut.labbooking.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.DeviceMapper;
import com.whut.labbooking.mapper.ReservationBlockMapper;
import com.whut.labbooking.mapper.ReservationMapper;
import com.whut.labbooking.mapper.UserMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

/**
 * 运营看板数据：使用率、高峰、违约率、信用分布——用数据支撑“该加几台设备”的决策。
 */
@Service
@RequiredArgsConstructor
public class StatsService {

    private final ReservationMapper reservationMapper;
    private final ReservationBlockMapper blockMapper;
    private final DeviceMapper deviceMapper;
    private final UserMapper userMapper;
    private final SlotService slotService;

    public Map<String, Object> overview(LocalDate from, LocalDate to) {
        Map<String, Object> data = new LinkedHashMap<>();

        List<Reservation> all = reservationMapper.selectList(Wrappers.<Reservation>lambdaQuery()
                .ge(Reservation::getBookDate, from)
                .le(Reservation::getBookDate, to));

        Map<String, Long> statusCounts = new LinkedHashMap<>();
        for (String s : List.of(Reservation.STATUS_PENDING, Reservation.STATUS_APPROVED,
                Reservation.STATUS_CHECKED_IN, Reservation.STATUS_COMPLETED,
                Reservation.STATUS_REJECTED, Reservation.STATUS_CANCELLED, Reservation.STATUS_NO_SHOW)) {
            statusCounts.put(s, all.stream().filter(r -> s.equals(r.getStatus())).count());
        }
        long finished = statusCounts.get(Reservation.STATUS_COMPLETED)
                + statusCounts.get(Reservation.STATUS_NO_SHOW)
                + statusCounts.get(Reservation.STATUS_CHECKED_IN);
        long noShow = statusCounts.get(Reservation.STATUS_NO_SHOW);
        data.put("total", all.size());
        data.put("statusCounts", statusCounts);
        data.put("noShowRate", finished == 0 ? 0.0 : Math.round(noShow * 1000.0 / finished) / 10.0);
        data.put("from", from);
        data.put("to", to);

        // 设备使用率
        long days = Math.max(1, ChronoUnit.DAYS.between(from, to) + 1);
        List<Device> devices = deviceMapper.selectList(Wrappers.emptyWrapper());
        Map<Long, Long> booked = blockMapper.countBlocksByDevice(from, to).stream()
                .collect(Collectors.toMap(
                        m -> ((Number) m.get("deviceId")).longValue(),
                        m -> ((Number) m.get("blocks")).longValue()));
        long capacityPerDevice = (long) slotService.totalBlocks() * days;
        List<Map<String, Object>> utilization = new ArrayList<>();
        for (Device d : devices) {
            long used = booked.getOrDefault(d.getId(), 0L);
            double rate = capacityPerDevice == 0 ? 0 : Math.round(used * 1000.0 / capacityPerDevice) / 10.0;
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("deviceId", d.getId());
            item.put("name", d.getName());
            item.put("usedBlocks", used);
            item.put("capacityBlocks", capacityPerDevice);
            item.put("rate", rate);
            utilization.add(item);
        }
        data.put("utilization", utilization);

        // 高峰时段
        Map<Integer, Long> byIndex = blockMapper.countBlocksByIndex(from, to).stream()
                .collect(Collectors.toMap(
                        m -> ((Number) m.get("blockIndex")).intValue(),
                        m -> ((Number) m.get("cnt")).longValue()));
        List<Map<String, Object>> peaks = new ArrayList<>();
        for (int i = 0; i < slotService.totalBlocks(); i++) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("index", i);
            item.put("label", slotService.blockOf(i).label());
            item.put("count", byIndex.getOrDefault(i, 0L));
            peaks.add(item);
        }
        data.put("peakSlots", peaks);

        // 用户信用
        List<User> users = userMapper.selectList(Wrappers.<User>lambdaQuery().eq(User::getRole, "student"));
        long banned = users.stream().filter(u -> !"active".equals(u.getStatus())).count();
        double avgCredit = users.stream().filter(u -> u.getCreditScore() != null)
                .mapToInt(User::getCreditScore).average().orElse(100);
        data.put("studentCount", users.size());
        data.put("bannedCount", banned);
        data.put("avgCredit", Math.round(avgCredit * 10) / 10.0);
        data.put("lowCredit", users.stream()
                .filter(u -> u.getCreditScore() != null && u.getCreditScore() < 80).count());

        // 活跃度：预约人数 / 学生总数
        long activeUsers = all.stream().map(Reservation::getUserId).filter(Objects::nonNull).distinct().count();
        data.put("activeUsers", activeUsers);
        return data;
    }

    /** 设备 × 时段热度：管理员据此判断「该不该延长开放时间、该加哪台设备」。 */
    public Map<String, Object> heatmap(LocalDate from, LocalDate to) {
        List<Device> devices = deviceMapper.selectList(Wrappers.<Device>lambdaQuery().orderByAsc(Device::getId));
        long[][] matrix = new long[devices.size()][slotService.totalBlocks()];
        java.util.Map<Long, Integer> indexOf = new java.util.HashMap<>();
        for (int i = 0; i < devices.size(); i++) {
            indexOf.put(devices.get(i).getId(), i);
        }
        List<Map<String, Object>> rows = blockMapper.countDeviceBlockMatrix(from, to);
        for (Map<String, Object> row : rows) {
            Long deviceId = ((Number) row.get("deviceId")).longValue();
            int blockIndex = ((Number) row.get("blockIndex")).intValue();
            long cnt = ((Number) row.get("cnt")).longValue();
            Integer i = indexOf.get(deviceId);
            if (i != null && blockIndex >= 0 && blockIndex < slotService.totalBlocks()) {
                matrix[i][blockIndex] = cnt;
            }
        }
        List<Map<String, Object>> cells = new ArrayList<>();
        long max = 1;
        for (int i = 0; i < devices.size(); i++) {
            for (int j = 0; j < matrix[i].length; j++) {
                max = Math.max(max, matrix[i][j]);
            }
        }
        for (int i = 0; i < devices.size(); i++) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("deviceId", devices.get(i).getId());
            item.put("name", devices.get(i).getName());
            List<Long> values = new ArrayList<>();
            for (long v : matrix[i]) {
                values.add(v);
            }
            item.put("values", values);
            cells.add(item);
        }
        List<String> labels = new ArrayList<>();
        for (int j = 0; j < slotService.totalBlocks(); j++) {
            labels.add(slotService.blockOf(j).label());
        }
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("from", from);
        data.put("to", to);
        data.put("labels", labels);
        data.put("max", max);
        data.put("devices", cells);
        return data;
    }

    /** 导出 CSV（含 BOM，Excel 直接打开不乱码）。 */
    public String exportCsv(String type, LocalDate from, LocalDate to) {
        StringBuilder sb = new StringBuilder();
        sb.append('\uFEFF');
        if ("devices".equals(type)) {
            sb.append("设备编号,设备名称,分类,位置,状态,是否需审批,单日最多,单次最长(分钟)\n");
            for (Device d : deviceMapper.selectList(Wrappers.<Device>lambdaQuery().orderByAsc(Device::getId))) {
                sb.append(csv(d.getCode())).append(',').append(csv(d.getName())).append(',')
                        .append(csv(d.getCategory())).append(',').append(csv(d.getLocation())).append(',')
                        .append(csv(d.getStatus())).append(',')
                        .append(Boolean.TRUE.equals(d.getNeedApproval()) ? "是" : "否").append(',')
                        .append(d.getMaxPerDay()).append(',').append(d.getMaxDurationMin()).append('\n');
            }
            return sb.toString();
        }
        sb.append("预约编号,设备,预约人,日期,开始,结束,时长(分钟),状态,来源,用途\n");
        List<Reservation> list = reservationMapper.selectList(Wrappers.<Reservation>lambdaQuery()
                .ge(Reservation::getBookDate, from)
                .le(Reservation::getBookDate, to)
                .orderByAsc(Reservation::getBookDate).orderByAsc(Reservation::getStartTime));
        java.util.Map<Long, String> deviceNames = deviceMapper.selectBatchIds(
                        list.stream().map(Reservation::getDeviceId).distinct().toList())
                .stream().collect(Collectors.toMap(Device::getId, Device::getName));
        java.util.Map<Long, String> userNames = userMapper.selectBatchIds(
                        list.stream().map(Reservation::getUserId).distinct().toList())
                .stream().collect(Collectors.toMap(User::getId, User::getRealName));
        for (Reservation r : list) {
            long minutes = java.time.Duration.between(r.getStartTime(), r.getEndTime()).toMinutes();
            sb.append(csv(r.getCode())).append(',')
                    .append(csv(deviceNames.getOrDefault(r.getDeviceId(), ""))).append(',')
                    .append(csv(userNames.getOrDefault(r.getUserId(), ""))).append(',')
                    .append(r.getBookDate()).append(',')
                    .append(r.getStartTime()).append(',').append(r.getEndTime()).append(',')
                    .append(minutes).append(',')
                    .append(csv(r.getStatus())).append(',')
                    .append(csv(r.getSource())).append(',')
                    .append(csv(r.getPurpose())).append('\n');
        }
        return sb.toString();
    }

    private String csv(String value) {
        if (value == null) {
            return "";
        }
        String v = value.replace("\"", "\"\"");
        return v.contains(",") || v.contains("\"") || v.contains("\n") ? "\"" + v + "\"" : v;
    }
}
