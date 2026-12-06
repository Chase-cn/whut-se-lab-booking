package com.whut.labbooking.config;

import com.whut.labbooking.entity.*;
import com.whut.labbooking.mapper.*;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * 演示数据：账号、设备、策略、样例预约与候补。
 * <p>
 * 分两层：第一层是评审用的固定样例（admin/t01..t06、4 台设备、4 单预约，冒烟测试依赖其 ID 与状态），
 * 第二层按"真实实验室一个月的使用量"铺量，让列表、统计、热力图、通知、审计都有内容。
 * 只在空库时执行，避免覆盖真实数据。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder implements CommandLineRunner {

    private static final String[] EXTRA_NAMES = {
            "周涛", "吴倩", "郑凯", "孙悦", "马超", "黄蕾", "徐浩", "朱琳", "胡军", "郭静",
            "何鹏", "高峰", "林芳", "罗强", "梁雪", "宋佳", "谢鑫", "韩雨", "曹阳"
    };

    private static final String[] GPU_PURPOSES = {
            "深度学习课程作业训练", "大规模点云重建", "CUDA 并行算法实验", "毕业设计模型微调", "三维渲染批量出图"
    };
    private static final String[] ARM_PURPOSES = {
            "机械臂视觉抓取实验", "人机协作安全测试", "ROS 导航课程项目", "六轴轨迹规划验证"
    };
    private static final String[] MAKE_PURPOSES = {
            "课程设计外壳打印", "结构件试制", "样件精度验证", "激光切割展板制作", "齿轮箱装配体打印"
    };
    private static final String[] ELEC_PURPOSES = {
            "嵌入式联调", "PCB 信号完整性测试", "射频滤波器调试", "单片机课程实验", "电源纹波测量"
    };
    private static final String[] XR_PURPOSES = {
            "VR 用户可用性测试", "交互原型验证", "虚拟装配场景试用"
    };
    private static final String[] CANCEL_REASONS = {
            "课程临时调整，改天再约", "指导教师出差，实验顺延", "设备耗材不足，主动取消", "组员请假，人数不够"
    };
    private static final String[] APPEAL_REASONS = {
            "当天实验室临时断电，未能签到，非本人原因",
            "已到场但签到入口打不开，现场管理员可证明",
            "突发急性肠胃炎去医院，已在群里报备"
    };

    private final UserMapper userMapper;
    private final DeviceMapper deviceMapper;
    private final PolicyMapper policyMapper;
    private final ReservationMapper reservationMapper;
    private final ReservationBlockMapper blockMapper;
    private final WaitlistMapper waitlistMapper;
    private final NotificationMapper notificationMapper;
    private final AuditLogMapper auditLogMapper;
    private final FavoriteMapper favoriteMapper;
    private final AppealMapper appealMapper;
    private final RepairTicketMapper repairTicketMapper;
    private final MaintenancePlanMapper maintenancePlanMapper;
    private final RoleMapper roleMapper;
    private final UserRoleMapper userRoleMapper;
    private final BCryptPasswordEncoder encoder;

    /** deviceId -> date -> 28 个时段是否被占用，保证批量数据不撞唯一索引 */
    private final Map<Long, Map<LocalDate, boolean[]>> usedSlots = new HashMap<>();
    private final Map<Long, Boolean> needApprovalByDevice = new HashMap<>();
    private final List<Long> studentIds = new ArrayList<>();
    /** t01/t02 之外的学生，批量未来数据只用他们 */
    private final List<Long> futureStudents = new ArrayList<>();
    private Random rnd;
    private int seq = 0;

    @Override
    @Transactional
    public void run(String... args) {
        if (userMapper.selectCount(null) > 0) {
            log.info("seed skipped: data exists");
            return;
        }
        rnd = new Random(20261212L);
        String pwd = encoder.encode("123456");
        seedBase(pwd);
        seedBulk();
        log.info("seed done: users={}, devices={}, reservations={}, blocks={}, waitlist={}, notifications={}, audit={}",
                userMapper.selectCount(null), deviceMapper.selectCount(null), reservationMapper.selectCount(null),
                blockMapper.selectCount(null), waitlistMapper.selectCount(null),
                notificationMapper.selectCount(null), auditLogMapper.selectCount(null));
    }

    // ------------------------------------------------------------------ 第一层：评审样例

    private void seedBase(String pwd) {
        seedRoles();
        Long adminId = user("admin", "系统管理员", "admin", 100, "active", pwd);
        Long t01 = user("t01", "张明", "student", 100, "active", pwd);
        Long t02 = user("t02", "李婷", "student", 100, "active", pwd);
        Long t03 = user("t03", "王磊", "student", 96, "active", pwd);
        Long t04 = user("t04", "赵雪", "student", 88, "active", pwd);
        Long t05 = user("t05", "陈皓", "student", 100, "active", pwd);
        Long t06 = user("t06", "刘洋", "student", 100, "active", pwd);
        // 演示多角色：王磊既是学生，也是设备管理员（能进管理台，但看不到用户/策略/审计）
        userRoleMapper.insert(new UserRole(t03, Role.DEVICE_ADMIN));
        studentIds.add(t01);
        studentIds.add(t02);
        studentIds.add(t03);
        studentIds.add(t04);
        studentIds.add(t05);
        studentIds.add(t06);

        Long gpu = device("GPU-01", "图形工作站 Z6", "计算", "信息楼 302", 2, "RTX 4090 · 渲染/训练", true);
        Long arm = device("ARM-01", "协作机械臂 UR5", "机器人", "信息楼 305", 1, "六轴 · 视觉分拣实验", true);
        Long printer = device("3DP-01", "光固化 3D 打印机", "制造", "工程训练中心", 1, "精度 0.05mm · 树脂耗材", false);
        Long scope = device("OSC-01", "数字示波器台", "电子", "信息楼 401", 4, "4 通道 200MHz · 嵌入式调试", false);

        policies();
        LocalDate today = LocalDate.now();

        // 昨天：已完成（王磊）+ 违约（赵雪，已扣分）
        reservation(t03, gpu, today.minusDays(1), 4, 7, Reservation.STATUS_COMPLETED, "GPU 渲染课程作业", 1);
        reservation(t04, arm, today.minusDays(1), 10, 11, Reservation.STATUS_NO_SHOW, "机械臂抓取实验", 1);

        // 今天：待审核（张明）
        reservation(t01, printer, today, 18, 21, Reservation.STATUS_PENDING, "课程设计外壳打印", 2);

        // 明天：已通过（李婷），另一位同学候补同一时段
        Long r5 = reservation(t02, scope, today.plusDays(1), 8, 9, Reservation.STATUS_APPROVED, "嵌入式联调", 2);
        waitlist(t06, scope, today.plusDays(1), 8, 9, "想同步调试，先排队", "waiting");

        log.info("seed base: users=7, devices=4, reservations=4, waitlist=1 (reservation#{} approved)", r5);
    }

    // ------------------------------------------------------------------ 第二层：一个月的真实使用量

    private void seedBulk() {
        LocalDate today = LocalDate.now();

        // 8 台新增设备
        Long gpu2 = device("GPU-02", "图形工作站 Z6-02", "计算", "信息楼 302", 2, "RTX 4090 · 点云/仿真", true);
        Long arm2 = device("ARM-02", "协作机械臂 UR5e", "机器人", "信息楼 305", 1, "六轴 · 力控装配", true);
        Long fdm = device("3DP-02", "FDM 3D 打印机", "制造", "工程训练中心", 1, "精度 0.1mm · PLA/PETG", false);
        Long laser = device("LAS-01", "激光切割机", "制造", "工程训练中心", 1, "亚克力/木板 · 需安全培训", true);
        Long osc2 = device("OSC-02", "数字示波器台", "电子", "信息楼 401", 4, "4 通道 200MHz · 电源测试", false);
        Long sa = device("SA-01", "频谱分析仪", "电子", "信息楼 402", 2, "9kHz-3GHz · 射频实验", true);
        Long emb = device("EMB-01", "嵌入式开发台", "电子", "信息楼 405", 6, "STM32/树莓派 · 课程实验", false);
        Long vr = device("VR-01", "VR 交互套件", "交互", "信息楼 501", 2, "Quest 3 · 用户研究", false);

        // 19 名普通学生：学号登录，信用分有高有低
        for (int i = 0; i < EXTRA_NAMES.length; i++) {
            int credit = i == 3 ? 55 : (i == 7 ? 68 : i == 11 ? 72 : 92 + rnd.nextInt(9));
            String status = i == 15 ? "banned" : "active";
            String username = "2022" + String.format("%04d", 3101 + i * 7);
            Long id = user(username, EXTRA_NAMES[i], "student", credit, status, encoder.encode("123456"));
            studentIds.add(id);
        }
        futureStudents.addAll(studentIds.subList(6, studentIds.size()));

        List<Long> allDevices = new ArrayList<>(List.of(gpu2, arm2, fdm, laser, osc2, sa, emb, vr));
        // 设备 1~4 的历史数据
        List<Long> legacy = List.of(1L, 2L, 3L, 4L);

        // 维护计划：占满整天的两台设备，生成预约时避开
        maintenance(laser, today.plusDays(3), today.plusDays(3), "激光设备年度保养（光路校准）");
        maintenance(emb, today.plusDays(5), today.plusDays(5), "开发台主板批量更换");

        // 过去 14 天：所有设备按每天 1~3 单铺满
        List<Long> all = new ArrayList<>(legacy);
        all.addAll(allDevices);
        for (Long dev : all) {
            for (int k = 1; k <= 14; k++) {
                LocalDate date = today.minusDays(k);
                int count = 1 + rnd.nextInt(3);
                for (int c = 0; c < count; c++) {
                    bookPastOrFuture(dev, date, false);
                }
            }
        }

        // 今天到未来 7 天：新设备每天 1~2 单；老设备只补今天与 +2 之后（保护冒烟用例的明天时段）
        for (Long dev : allDevices) {
            for (int k = 0; k <= 7; k++) {
                LocalDate date = today.plusDays(k);
                if (isMaintenanceDay(dev, date)) {
                    continue;
                }
                int count = 1 + rnd.nextInt(2);
                for (int c = 0; c < count; c++) {
                    bookPastOrFuture(dev, date, true);
                }
            }
        }
        for (Long dev : legacy) {
            bookPastOrFuture(dev, today, true);
            for (int k = 2; k <= 7; k++) {
                bookPastOrFuture(dev, today.plusDays(k), true);
            }
        }

        // 候补：8 条，集中在新设备的未来时段
        List<Long> futureDevices = new ArrayList<>(allDevices);
        for (int i = 0; i < 8; i++) {
            Long dev = futureDevices.get(rnd.nextInt(futureDevices.size()));
            LocalDate date = today.plusDays(1 + rnd.nextInt(6));
            int start = 4 + rnd.nextInt(12);
            Long uid = randomStudent();
            String wlStatus = i < 2 ? "promoted" : "waiting";
            Long wlId = waitlist(uid, dev, date, start, Math.min(start + 1, 27), purposeOf(dev), wlStatus);
            notifyUser(uid, "system", "已加入候补", "候补顺位已记录，时段释放后自动补位", wlId);
            audit(uid, "学生", "WAITLIST_JOIN", "waitlist", String.valueOf(wlId), "设备#" + dev + " " + date);
        }

        // 收藏：每个活跃学生 1~3 台
        for (Long uid : studentIds) {
            int n = 1 + rnd.nextInt(3);
            for (int i = 0; i < n; i++) {
                favorite(uid, 1L + rnd.nextInt(12));
            }
        }

        // 报修工单：6 张，覆盖各种状态
        repair(laser, randomStudent(), "激光管功率衰减，切割面发黄", "high", RepairTicket.FIXED,
                "已更换激光管并校准，测试正常", today.minusDays(6));
        repair(osc2, randomStudent(), "示波器 CH3 通道无信号", "mid", RepairTicket.PROCESSING,
                "已返厂检测，预计三天内回复", today.minusDays(2));
        repair(vr, randomStudent(), "手柄摇杆漂移，使用中人物会自己走", "low", RepairTicket.REPORTED, null, today.minusDays(1));
        repair(fdm, randomStudent(), "喷头堵塞，打印件缺料", "mid", RepairTicket.FIXED,
                "已清理喷头并更换 PTFE 管", today.minusDays(9));
        repair(sa, randomStudent(), "开机自检报 E-21 错误", "high", RepairTicket.REPORTED, null, today);
        repair(arm2, randomStudent(), "末端夹爪气路漏气", "low", RepairTicket.REJECTED,
                "经核实为耗材老化，已通知学生更换夹爪", today.minusDays(4));

        // 违约申诉：2 单待审 + 1 单已采纳
        appealPendingOrAccepted(today);
    }

    private void appealPendingOrAccepted(LocalDate today) {
        List<Reservation> noShows = reservationMapper.selectList(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<Reservation>lambdaQuery()
                        .eq(Reservation::getStatus, Reservation.STATUS_NO_SHOW)
                        .orderByDesc(Reservation::getId)
                        .last("limit 4"));
        int i = 0;
        for (Reservation r : noShows) {
            if (r.getUserId() != null && studentIds.contains(r.getUserId()) && i < 3) {
                appeal(r, APPEAL_REASONS[i % APPEAL_REASONS.length], i == 2);
                i++;
            }
        }
        log.info("seed appeal: {} 条申诉（含 1 条已采纳）", i);
    }

    // ------------------------------------------------------------------ 生成单元

    private void bookPastOrFuture(Long deviceId, LocalDate date, boolean future) {
        boolean drop = rnd.nextInt(100) < (future ? 5 : 6);
        int len = 1 + rnd.nextInt(4);
        Integer start = drop ? Integer.valueOf(rnd.nextInt(28 - len)) : allocate(deviceId, date, len);
        if (start == null) {
            return;
        }
        int end = Math.min(start + len - 1, 27);
        // 主动取消的单不落占用块，状态固定为 cancelled，避免随机时段撞唯一索引
        String status = drop ? Reservation.STATUS_CANCELLED : decideStatus(deviceId, date, start, end, future);
        boolean cancelled = Reservation.STATUS_CANCELLED.equals(status);
        Long userId = randomStudentFor(future);
        LocalDateTime createdAt = LocalDateTime.of(date, timeOf(start)).minusDays(2).plusHours(rnd.nextInt(20));
        if (createdAt.isAfter(LocalDateTime.now())) {
            createdAt = LocalDateTime.now().minusHours(3);
        }
        String purpose = purposeOf(deviceId);
        Long rid = insertReservation(userId, deviceId, date, start, end, status, purpose,
                1 + rnd.nextInt(4), createdAt, cancelled);
        notifyForReservation(rid, userId, status, date, timeOf(start), cancelled);
        audit(userId, nameOf(userId), actionOf(status), "reservation", String.valueOf(rid),
                deviceName(deviceId) + " " + date + " " + timeOf(start));
    }

    private String decideStatus(Long deviceId, LocalDate date, int start, int end, boolean future) {
        LocalDateTime startDt = LocalDateTime.of(date, timeOf(start));
        LocalDateTime endDt = LocalDateTime.of(date, timeOf(end));
        LocalDateTime now = LocalDateTime.now();
        if (date.isBefore(LocalDate.now())) {
            int r = rnd.nextInt(100);
            if (r < 6) {
                return Reservation.STATUS_NO_SHOW;
            }
            if (r < 12) {
                return Reservation.STATUS_CANCELLED;
            }
            return Reservation.STATUS_COMPLETED;
        }
        if (endDt.isBefore(now)) {
            return Reservation.STATUS_COMPLETED;
        }
        if (startDt.isBefore(now) && endDt.isAfter(now)) {
            return Reservation.STATUS_CHECKED_IN;
        }
        if (!future) {
            return Reservation.STATUS_COMPLETED;
        }
        boolean needAppr = Boolean.TRUE.equals(needApprovalByDevice.get(deviceId));
        if (needAppr && rnd.nextInt(100) < 30) {
            return Reservation.STATUS_PENDING;
        }
        return Reservation.STATUS_APPROVED;
    }

    private String purposeOf(Long deviceId) {
        String category = categoryOf(deviceId);
        String[] pool = switch (category) {
            case "计算" -> GPU_PURPOSES;
            case "机器人" -> ARM_PURPOSES;
            case "制造" -> MAKE_PURPOSES;
            case "电子" -> ELEC_PURPOSES;
            default -> XR_PURPOSES;
        };
        return pool[rnd.nextInt(pool.length)];
    }

    private final Map<Long, String> deviceCategory = new HashMap<>();
    private final Map<Long, String> deviceNameCache = new HashMap<>();

    private String categoryOf(Long deviceId) {
        return deviceCategory.computeIfAbsent(deviceId, id -> {
            Device d = deviceMapper.selectById(id);
            return d == null ? "电子" : d.getCategory();
        });
    }

    private String deviceName(Long deviceId) {
        return deviceNameCache.computeIfAbsent(deviceId, id -> {
            Device d = deviceMapper.selectById(id);
            return d == null ? "设备#" + id : d.getName();
        });
    }

    private Long randomStudent() {
        return studentIds.get(rnd.nextInt(studentIds.size()));
    }

    /** 未来预约不排给 t01/t02：冒烟测试要在这两个账号上新建预约，避免撞"同时进行中上限" */
    private Long randomStudentFor(boolean future) {
        List<Long> pool = future ? futureStudents : studentIds;
        return pool.get(rnd.nextInt(pool.size()));
    }

    private String nameOf(Long userId) {
        User u = userMapper.selectById(userId);
        return u == null ? "学生" : u.getRealName();
    }

    private String actionOf(String status) {
        return switch (status) {
            case Reservation.STATUS_COMPLETED -> "RESERVE_COMPLETE";
            case Reservation.STATUS_NO_SHOW -> "RESERVE_NOSHOW_AUTO";
            case Reservation.STATUS_CANCELLED -> "RESERVE_CANCEL";
            case Reservation.STATUS_CHECKED_IN -> "RESERVE_CHECKIN";
            default -> "RESERVE_CREATE";
        };
    }

    private boolean isMaintenanceDay(Long deviceId, LocalDate date) {
        return maintenancePlanMapper.selectCount(com.baomidou.mybatisplus.core.toolkit.Wrappers
                .<MaintenancePlan>lambdaQuery()
                .eq(MaintenancePlan::getDeviceId, deviceId)
                .le(MaintenancePlan::getStartDate, date)
                .ge(MaintenancePlan::getEndDate, date)) > 0;
    }

    private boolean[] slots(Long deviceId, LocalDate date) {
        return usedSlots.computeIfAbsent(deviceId, k -> new HashMap<>())
                .computeIfAbsent(date, k -> new boolean[28]);
    }

    private Integer allocate(Long deviceId, LocalDate date, int length) {
        boolean[] s = slots(deviceId, date);
        List<Integer> starts = new ArrayList<>();
        for (int i = 0; i + length <= 28; i++) {
            boolean ok = true;
            for (int j = i; j < i + length; j++) {
                if (s[j]) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                starts.add(i);
            }
        }
        if (starts.isEmpty()) {
            return null;
        }
        int start = starts.get(rnd.nextInt(starts.size()));
        for (int j = start; j < start + length; j++) {
            s[j] = true;
        }
        return start;
    }

    // ------------------------------------------------------------------ 基础写入

    private Long user(String username, String name, String role, int credit, String status, String pwd) {
        User u = new User();
        u.setUsername(username);
        u.setPasswordHash(pwd);
        u.setRealName(name);
        u.setRole(role);
        u.setCreditScore(credit);
        u.setStatus(status);
        int age = rnd == null ? 30 : rnd.nextInt(90);
        u.setCreatedAt(LocalDateTime.now().minusDays(60L + age));
        userMapper.insert(u);
        if ("admin".equals(role)) {
            userRoleMapper.insert(new UserRole(u.getId(), Role.SYS_ADMIN));
            userRoleMapper.insert(new UserRole(u.getId(), Role.DEVICE_ADMIN));
        }
        userRoleMapper.insert(new UserRole(u.getId(), Role.STUDENT));
        return u.getId();
    }

    private void seedRoles() {
        role("STUDENT", "学生", "设备发现、预约、通知、候补与违约申诉", 1);
        role("DEVICE_ADMIN", "设备管理员", "预约审批、设备台账、报修、维护、申诉与统计", 2);
        role("SYS_ADMIN", "系统管理员", "用户与角色、业务策略、审计日志及全部管理权限", 3);
    }

    private void role(String code, String name, String desc, int sort) {
        if (roleMapper.selectById(code) != null) {
            return;
        }
        Role r = new Role();
        r.setCode(code);
        r.setName(name);
        r.setDescription(desc);
        r.setSort(sort);
        roleMapper.insert(r);
    }

    private Long device(String code, String name, String category, String location, int capacity,
                        String desc, boolean needApproval) {
        Device d = new Device();
        d.setCode(code);
        d.setName(name);
        d.setCategory(category);
        d.setLocation(location);
        d.setCapacity(capacity);
        d.setDescription(desc);
        d.setStatus(Device.AVAILABLE);
        d.setNeedApproval(needApproval);
        d.setAdvanceDays(7);
        d.setMaxDurationMin(240);
        d.setMaxPerDay(3);
        d.setCreatedAt(LocalDateTime.now());
        deviceMapper.insert(d);
        deviceCategory.put(d.getId(), category);
        deviceNameCache.put(d.getId(), name);
        needApprovalByDevice.put(d.getId(), needApproval);
        return d.getId();
    }

    private void policies() {
        policy("min_lead_minutes", "30", "最少提前预约分钟数");
        policy("max_blocks_per_day", "8", "每人每天最多预约的 30 分钟块数");
        policy("max_active_reservations", "5", "同时进行中的预约上限");
        policy("noshow_grace_minutes", "15", "开始后多久未签到判定违约");
        policy("noshow_deduct", "10", "违约扣除的信用分");
        policy("credit_ban_threshold", "60", "低于该信用分禁止预约");
        policy("cancel_notice_minutes", "60", "开始前多久内不可自行取消");
        policy("max_overlap_buffer", "15", "相邻预约的最小间隔分钟数");
        policy("checkin_advance_minutes", "30", "开始前多少分钟开放签到");
        policy("remind_before_minutes", "30", "预约开始前多少分钟推送提醒");
    }

    private void policy(String key, String value, String desc) {
        Policy p = new Policy();
        p.setPolicyKey(key);
        p.setPolicyValue(value);
        p.setDescription(desc);
        p.setUpdatedAt(LocalDateTime.now());
        policyMapper.insert(p);
    }

    /** 固定样例用的极简版本（时间取当下，状态决定是否留占用块） */
    private Long reservation(Long userId, Long deviceId, LocalDate date, int fromBlock, int toBlock,
                             String status, String purpose, int attendees) {
        LocalDateTime createdAt = LocalDateTime.now().minusDays(1);
        return insertReservation(userId, deviceId, date, fromBlock, toBlock, status, purpose, attendees,
                createdAt, false);
    }

    private Long insertReservation(Long userId, Long deviceId, LocalDate date, int fromBlock, int toBlock,
                                   String status, String purpose, int attendees,
                                   LocalDateTime createdAt, boolean cancelled) {
        Reservation r = new Reservation();
        r.setCode("R" + date.toString().replace("-", "") + "-" + String.format("%04d", ++seq % 9000 + 1000));
        r.setDeviceId(deviceId);
        r.setUserId(userId);
        r.setBookDate(date);
        r.setStartTime(timeOf(fromBlock));
        r.setEndTime(timeOf(Math.min(toBlock, 27)).plusMinutes(30));
        r.setPurpose(purpose);
        r.setAttendees(attendees);
        r.setStatus(status);
        r.setSource("student");
        r.setCreatedAt(createdAt);
        r.setUpdatedAt(createdAt.plusMinutes(5));
        if (Reservation.STATUS_COMPLETED.equals(status) || Reservation.STATUS_CHECKED_IN.equals(status)) {
            r.setCheckinAt(LocalDateTime.of(date, timeOf(fromBlock)));
            r.setReviewerId(1L);
            r.setReviewedAt(createdAt.plusHours(2));
        }
        if (Reservation.STATUS_APPROVED.equals(status) || Reservation.STATUS_REJECTED.equals(status)) {
            r.setReviewerId(1L);
            r.setReviewedAt(createdAt.plusHours(2 + rnd.nextInt(10)));
            r.setReviewComment(Reservation.STATUS_APPROVED.equals(status) ? "符合安全规范，注意登记" : "该时段已排实验课");
        }
        if (Reservation.STATUS_CANCELLED.equals(status)) {
            r.setCancelledAt(createdAt.plusHours(3 + rnd.nextInt(20)));
            r.setCancelReason(CANCEL_REASONS[rnd.nextInt(CANCEL_REASONS.length)]);
        }
        if (Reservation.STATUS_NO_SHOW.equals(status)) {
            r.setReviewerId(1L);
            r.setReviewedAt(LocalDateTime.of(date, timeOf(fromBlock)).plusMinutes(15));
        }
        reservationMapper.insert(r);
        // 违约/取消不留占用块，其余保留
        boolean keep = !Reservation.STATUS_NO_SHOW.equals(status) && !Reservation.STATUS_CANCELLED.equals(status);
        if (keep) {
            boolean[] s = slots(deviceId, date);
            for (int i = fromBlock; i <= Math.min(toBlock, 27); i++) {
                if (!s[i]) {
                    s[i] = true;
                }
                ReservationBlock b = new ReservationBlock();
                b.setDeviceId(deviceId);
                b.setBookDate(date);
                b.setBlockIndex(i);
                b.setReservationId(r.getId());
                blockMapper.insert(b);
            }
        }
        return r.getId();
    }

    private Long waitlist(Long userId, Long deviceId, LocalDate date, int fromBlock, int toBlock,
                          String purpose, String status) {
        Waitlist w = new Waitlist();
        w.setUserId(userId);
        w.setDeviceId(deviceId);
        w.setBookDate(date);
        w.setStartTime(timeOf(fromBlock));
        w.setEndTime(timeOf(Math.min(toBlock, 27)).plusMinutes(30));
        w.setPurpose(purpose);
        w.setAttendees(1);
        w.setStatus(status);
        w.setCreatedAt(LocalDateTime.now().minusDays(1));
        waitlistMapper.insert(w);
        return w.getId();
    }

    private void favorite(Long userId, Long deviceId) {
        Long exists = favoriteMapper.selectCount(com.baomidou.mybatisplus.core.toolkit.Wrappers
                .<Favorite>lambdaQuery()
                .eq(Favorite::getUserId, userId)
                .eq(Favorite::getDeviceId, deviceId));
        if (exists != null && exists > 0) {
            return;
        }
        Favorite f = new Favorite();
        f.setUserId(userId);
        f.setDeviceId(deviceId);
        f.setCreatedAt(LocalDateTime.now().minusDays(rnd.nextInt(20)));
        favoriteMapper.insert(f);
    }

    private void appeal(Reservation r, String reason, boolean accepted) {
        Appeal a = new Appeal();
        a.setReservationId(r.getId());
        a.setUserId(r.getUserId());
        a.setReason(reason);
        a.setStatus(accepted ? "accepted" : "pending");
        a.setCreatedAt(LocalDateTime.now().minusDays(2));
        if (accepted) {
            a.setHandlerId(1L);
            a.setHandleComment("情况属实，予以撤销");
            a.setHandledAt(LocalDateTime.now().minusDays(1));
        }
        appealMapper.insert(a);
        notifyUser(r.getUserId(), "system", "申诉已提交", "管理员会在 1 个工作日内处理", a.getId());
        audit(r.getUserId(), nameOf(r.getUserId()), "APPEAL_SUBMIT", "reservation",
                String.valueOf(r.getId()), reason);
        if (accepted) {
            audit(1L, "系统管理员", "APPEAL_ACCEPT", "reservation", String.valueOf(r.getId()), "情况属实，予以撤销");
            notifyUser(r.getUserId(), "appeal", "申诉已通过", "违约记录已撤销，信用分已回补", a.getId());
            User u = userMapper.selectById(r.getUserId());
            if (u != null && u.getCreditScore() != null) {
                u.setCreditScore(Math.min(100, u.getCreditScore() + 10));
                userMapper.updateById(u);
            }
        }
    }

    private void repair(Long deviceId, Long userId, String desc, String severity, String status,
                        String comment, LocalDate date) {
        RepairTicket t = new RepairTicket();
        t.setDeviceId(deviceId);
        t.setUserId(userId);
        t.setDescription(desc);
        t.setSeverity(severity);
        t.setStatus(status);
        t.setCreatedAt(date.atTime(9 + rnd.nextInt(8), rnd.nextInt(60)));
        if (!RepairTicket.REPORTED.equals(status)) {
            t.setHandlerId(1L);
            t.setHandleComment(comment);
            t.setHandledAt(t.getCreatedAt().plusHours(6 + rnd.nextInt(40)));
        }
        repairTicketMapper.insert(t);
        notifyUser(userId, "repair", "报修已登记", deviceName(deviceId) + "：" + desc, t.getId());
        audit(userId, nameOf(userId), "REPAIR_REPORT", "device", String.valueOf(deviceId), desc);
        if (t.getHandledAt() != null) {
            audit(1L, "系统管理员", "REPAIR_HANDLE", "device", String.valueOf(deviceId),
                    status + "：" + comment);
            notifyUser(userId, "repair", "报修处理进展",
                    deviceName(deviceId) + "：" + (comment == null ? status : comment), t.getId());
        }
    }

    private void maintenance(Long deviceId, LocalDate from, LocalDate to, String reason) {
        MaintenancePlan p = new MaintenancePlan();
        p.setDeviceId(deviceId);
        p.setStartDate(from);
        p.setEndDate(to);
        p.setReason(reason);
        p.setCreatedBy(1L);
        p.setCreatedAt(LocalDateTime.now().minusDays(1));
        maintenancePlanMapper.insert(p);
        // 维护日整段置为已占用，批量预约不会排进去
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            boolean[] s = slots(deviceId, d);
            for (int i = 0; i < s.length; i++) {
                s[i] = true;
            }
        }
        audit(1L, "系统管理员", "MAINTENANCE_CREATE", "device", String.valueOf(deviceId), reason);
    }

    private void notifyForReservation(Long rid, Long userId, String status, LocalDate date,
                                      LocalTime start, boolean cancelled) {
        switch (status) {
            case Reservation.STATUS_APPROVED -> {
                notifyUser(userId, "approve", "预约审核通过", "请按时到场，开始前 30 分钟可签到", rid);
                if (rnd.nextInt(100) < 35) {
                    notifyUser(userId, "remind", "预约即将开始", date + " " + start + " 记得准时到场", rid);
                }
            }
            case Reservation.STATUS_PENDING -> notifyUser(userId, "system", "预约已提交", "等待管理员审核", rid);
            case Reservation.STATUS_COMPLETED -> notifyUser(userId, "system", "使用完成", "本次使用已结束，欢迎评价设备状态", rid);
            case Reservation.STATUS_NO_SHOW -> notifyUser(userId, "noshow", "预约违约提醒", "逾期未签到已记违约，可提交申诉", rid);
            case Reservation.STATUS_CANCELLED -> notifyUser(userId, "system", "预约已取消",
                    cancelled ? "预约已取消，时段已释放" : "预约已取消", rid);
            case Reservation.STATUS_CHECKED_IN -> notifyUser(userId, "system", "签到成功", "设备已解锁，请注意安全", rid);
            default -> {
            }
        }
    }

    private void notifyUser(Long userId, String type, String title, String content, Long relatedId) {
        Notification n = new Notification();
        n.setUserId(userId);
        n.setType(type);
        n.setTitle(title);
        n.setContent(content);
        n.setRelatedId(relatedId);
        n.setIsRead(rnd.nextInt(100) < 55);
        n.setCreatedAt(LocalDateTime.now().minusHours(rnd.nextInt(72)));
        notificationMapper.insert(n);
    }

    private void audit(Long actorId, String actorName, String action, String targetType,
                       String targetId, String detail) {
        AuditLog row = new AuditLog();
        row.setActorId(actorId);
        row.setActorName(actorName);
        row.setAction(action);
        row.setTargetType(targetType);
        row.setTargetId(targetId);
        row.setDetail(detail);
        row.setCreatedAt(LocalDateTime.now().minusHours(rnd.nextInt(120)));
        auditLogMapper.insert(row);
    }

    private static LocalTime timeOf(int block) {
        return LocalTime.of(8, 0).plusMinutes(block * 30L);
    }
}
