package com.whut.labbooking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 违约申诉：学生对「未签到判违约」有异议时提交，管理员裁定后回补信用分。
 */
@Data
@TableName("appeal")
public class Appeal {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long reservationId;
    private Long userId;
    private String reason;
    private String status;
    private Long handlerId;
    private String handleComment;
    private LocalDateTime createdAt;
    private LocalDateTime handledAt;

    @TableField(exist = false)
    private String reservationCode;
    @TableField(exist = false)
    private String deviceName;
    @TableField(exist = false)
    private String userName;
}
