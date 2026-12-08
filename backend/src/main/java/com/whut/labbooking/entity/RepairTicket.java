package com.whut.labbooking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 设备报修单：学生发现故障后一键上报，管理员处置形成闭环。
 */
@Data
@TableName("repair_ticket")
public class RepairTicket {

    public static final String REPORTED = "reported";
    public static final String PROCESSING = "processing";
    public static final String FIXED = "fixed";
    public static final String REJECTED = "rejected";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long deviceId;
    private Long userId;
    private String description;
    private String severity;
    private String status;
    private Long handlerId;
    private String handleComment;
    private LocalDateTime createdAt;
    private LocalDateTime handledAt;

    @TableField(exist = false)
    private String deviceName;
    @TableField(exist = false)
    private String userName;
}
