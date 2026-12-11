package com.whut.labbooking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 维护计划：一段日期内该设备的时段自动置为「维护」，学生无法预约。
 */
@Data
@TableName("maintenance_plan")
public class MaintenancePlan {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long deviceId;
    private LocalDate startDate;
    private LocalDate endDate;
    private String reason;
    private Long createdBy;
    private LocalDateTime createdAt;

    @TableField(exist = false)
    private String deviceName;
}
