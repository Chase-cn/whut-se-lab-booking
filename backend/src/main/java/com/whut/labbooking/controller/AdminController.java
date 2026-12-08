package com.whut.labbooking.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.whut.labbooking.common.PageResult;
import com.whut.labbooking.common.Result;
import com.whut.labbooking.dto.ReviewRequest;
import com.whut.labbooking.entity.Appeal;
import com.whut.labbooking.entity.AuditLog;
import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.MaintenancePlan;
import com.whut.labbooking.entity.RepairTicket;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.entity.Role;
import com.whut.labbooking.entity.User;
import com.whut.labbooking.mapper.AuditLogMapper;
import com.whut.labbooking.security.RequireRole;
import com.whut.labbooking.security.UserContext;
import com.whut.labbooking.service.impl.*;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/admin")
@RequiredArgsConstructor
@RequireRole({Role.DEVICE_ADMIN, Role.SYS_ADMIN})
public class AdminController {

    private final ReservationService reservationService;
    private final DeviceService deviceService;
    private final PolicyService policyService;
    private final StatsService statsService;
    private final UserAdminService userAdminService;
    private final RoleService roleService;
    private final AuditLogMapper auditLogMapper;
    private final AppealService appealService;
    private final RepairService repairService;
    private final MaintenanceService maintenanceService;

    // ---------- 角色字典 ----------

    @GetMapping("/roles")
    @RequireRole({Role.STUDENT, Role.DEVICE_ADMIN, Role.SYS_ADMIN})
    public Result<List<Role>> roles() {
        return Result.ok(roleService.all());
    }

    // ---------- 预约审核与干预 ----------

    @GetMapping("/reservations")
    public Result<PageResult<Reservation>> reservations(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long deviceId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        UserContext.requireAdmin();
        return Result.ok(reservationService.pageAll(status, deviceId, from, to, page, size));
    }

    @PostMapping("/reservations/{id}/review")
    public Result<Reservation> review(@PathVariable Long id, @RequestBody ReviewRequest req) {
        UserContext.requireAdmin();
        return Result.ok(reservationService.review(id, Boolean.TRUE.equals(req.getApproved()),
                req.getComment(), UserContext.get()));
    }

    @PostMapping("/reservations/{id}/noshow")
    public Result<Void> noShow(@PathVariable Long id) {
        UserContext.requireAdmin();
        Reservation r = reservationService.requireReservation(id);
        reservationService.markNoShow(r, true);
        return Result.ok();
    }

    // ---------- 设备 ----------

    @PostMapping("/devices")
    public Result<Device> createDevice(@RequestBody Device device) {
        UserContext.requireAdmin();
        return Result.ok(deviceService.create(device));
    }

    @PutMapping("/devices/{id}")
    public Result<Device> updateDevice(@PathVariable Long id, @RequestBody Device device) {
        UserContext.requireAdmin();
        device.setId(id);
        return Result.ok(deviceService.update(device));
    }

    @PutMapping("/devices/{id}/status")
    public Result<Void> deviceStatus(@PathVariable Long id, @RequestBody Map<String, String> body) {
        UserContext.requireAdmin();
        deviceService.changeStatus(id, body.get("status"));
        return Result.ok();
    }

    // ---------- 策略 ----------

    @GetMapping("/policies")
    @RequireRole({Role.SYS_ADMIN})
    public Result<Map<String, Object>> policies() {
        UserContext.requireAdmin();
        return Result.ok(policyService.all());
    }

    @PutMapping("/policies/{key}")
    @RequireRole({Role.SYS_ADMIN})
    public Result<Map<String, Object>> updatePolicy(@PathVariable String key, @RequestBody Map<String, String> body) {
        UserContext.requireAdmin();
        policyService.update(key, body.get("value"));
        return Result.ok(policyService.all());
    }

    // ---------- 统计 / 审计 / 用户 ----------

    @GetMapping("/stats")
    public Result<Map<String, Object>> stats(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        UserContext.requireAdmin();
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(6) : from;
        return Result.ok(statsService.overview(start, end));
    }

    @GetMapping("/audit")
    @RequireRole({Role.SYS_ADMIN})
    public Result<PageResult<AuditLog>> audit(@RequestParam(defaultValue = "1") int page,
                                              @RequestParam(defaultValue = "20") int size) {
        UserContext.requireAdmin();
        IPage<AuditLog> p = auditLogMapper.selectPage(new Page<>(page, size),
                Wrappers.<AuditLog>lambdaQuery().orderByDesc(AuditLog::getId));
        return Result.ok(PageResult.of(p));
    }

    @GetMapping("/users")
    @RequireRole({Role.SYS_ADMIN})
    public Result<PageResult<User>> users(@RequestParam(defaultValue = "1") int page,
                                          @RequestParam(defaultValue = "10") int size,
                                          @RequestParam(required = false) String keyword) {
        UserContext.requireAdmin();
        return Result.ok(userAdminService.page(keyword, page, size));
    }

    @Data
    public static class StatusRequest {
        private String status;
    }

    @PutMapping("/users/{id}/status")
    @RequireRole({Role.SYS_ADMIN})
    public Result<Void> userStatus(@PathVariable Long id, @RequestBody StatusRequest req) {
        UserContext.requireAdmin();
        userAdminService.changeStatus(id, req.getStatus());
        return Result.ok();
    }

    @Data
    public static class CreditRequest {
        private Integer delta;
    }

    @PutMapping("/users/{id}/credit")
    @RequireRole({Role.SYS_ADMIN})
    public Result<Void> userCredit(@PathVariable Long id, @RequestBody CreditRequest req) {
        UserContext.requireAdmin();
        userAdminService.adjustCredit(id, req.getDelta() == null ? 0 : req.getDelta());
        return Result.ok();
    }

    @Data
    public static class RolesRequest {
        private List<String> roles;
    }

    /** 覆盖式设置角色，改完对方刷新即生效 */
    @PutMapping("/users/{id}/roles")
    @RequireRole({Role.SYS_ADMIN})
    public Result<List<String>> userRoles(@PathVariable Long id, @RequestBody RolesRequest req) {
        return Result.ok(roleService.assign(UserContext.get(), id, req.getRoles()));
    }

    // ---------- 违约申诉 ----------

    @GetMapping("/appeals")
    public Result<PageResult<Appeal>> appeals(@RequestParam(defaultValue = "1") int page,
                                              @RequestParam(defaultValue = "10") int size,
                                              @RequestParam(required = false) String status) {
        UserContext.requireAdmin();
        return Result.ok(appealService.pageAll(status, page, size));
    }

    @Data
    public static class AppealHandleRequest {
        private Boolean accepted;
        private String comment;
    }

    @PostMapping("/appeals/{id}/handle")
    public Result<Appeal> handleAppeal(@PathVariable Long id, @RequestBody AppealHandleRequest req) {
        UserContext.requireAdmin();
        return Result.ok(appealService.handle(id, Boolean.TRUE.equals(req.getAccepted()),
                req.getComment(), UserContext.get()));
    }

    // ---------- 设备健康：报修与维护 ----------

    @GetMapping("/repairs")
    public Result<PageResult<RepairTicket>> repairs(@RequestParam(defaultValue = "1") int page,
                                                    @RequestParam(defaultValue = "10") int size,
                                                    @RequestParam(required = false) String status) {
        UserContext.requireAdmin();
        return Result.ok(repairService.pageAll(status, page, size));
    }

    @Data
    public static class RepairHandleRequest {
        private String status;
        private String comment;
        private Boolean takeDeviceOffline;
    }

    @PostMapping("/repairs/{id}/handle")
    public Result<RepairTicket> handleRepair(@PathVariable Long id, @RequestBody RepairHandleRequest req) {
        UserContext.requireAdmin();
        return Result.ok(repairService.handle(id, req.getStatus(), req.getComment(),
                Boolean.TRUE.equals(req.getTakeDeviceOffline()), UserContext.get()));
    }

    @GetMapping("/maintenance")
    public Result<List<MaintenancePlan>> maintenance(@RequestParam(required = false) Long deviceId) {
        UserContext.requireAdmin();
        return Result.ok(maintenanceService.list(deviceId));
    }

    @Data
    public static class MaintenanceRequest {
        private LocalDate startDate;
        private LocalDate endDate;
        private String reason;
    }

    @PostMapping("/devices/{id}/maintenance")
    public Result<MaintenancePlan> createMaintenance(@PathVariable Long id,
                                                     @RequestBody MaintenanceRequest req) {
        UserContext.requireAdmin();
        return Result.ok(maintenanceService.create(id, req.getStartDate(), req.getEndDate(),
                req.getReason(), UserContext.get().getId()));
    }

    @DeleteMapping("/maintenance/{id}")
    public Result<Void> removeMaintenance(@PathVariable Long id) {
        UserContext.requireAdmin();
        maintenanceService.remove(id);
        return Result.ok();
    }

    // ---------- 数据决策：热力图与导出 ----------

    @GetMapping("/stats/heatmap")
    public Result<Map<String, Object>> heatmap(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        UserContext.requireAdmin();
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(6) : from;
        return Result.ok(statsService.heatmap(start, end));
    }

    @GetMapping("/stats/export")
    public ResponseEntity<byte[]> export(
            @RequestParam(defaultValue = "reservations") String type,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        UserContext.requireAdmin();
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        String csv = statsService.exportCsv(type, start, end);
        String filename = (type.equals("devices") ? "devices" : "reservations") + "-" + start + "_" + end + ".csv";
        return ResponseEntity.ok()
                .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
                .header("Content-Disposition", "attachment; filename=\"" + filename + "\"")
                .body(csv.getBytes(StandardCharsets.UTF_8));
    }
}
