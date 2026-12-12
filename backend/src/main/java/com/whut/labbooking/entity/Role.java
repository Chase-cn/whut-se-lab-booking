package com.whut.labbooking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("sys_role")
public class Role {

    public static final String STUDENT = "STUDENT";
    public static final String DEVICE_ADMIN = "DEVICE_ADMIN";
    public static final String SYS_ADMIN = "SYS_ADMIN";

    @TableId(type = IdType.INPUT)
    private String code;
    private String name;
    private String description;
    private Integer sort;
}
