package com.whut.labbooking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("device")
public class Device {

    public static final String AVAILABLE = "available";
    public static final String MAINTENANCE = "maintenance";
    public static final String DISABLED = "disabled";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String code;
    private String name;
    private String category;
    private String location;
    private Integer capacity;
    private String description;
    /** available / maintenance / disabled */
    private String status;
    private Boolean needApproval;
    private Integer advanceDays;
    private Integer maxDurationMin;
    private Integer maxPerDay;
    private LocalDateTime createdAt;
}
