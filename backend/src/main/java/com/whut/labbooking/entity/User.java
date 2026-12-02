package com.whut.labbooking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@TableName("sys_user")
public class User {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String username;
    private String passwordHash;
    private String realName;
    /** 旧字段，保留兼容；实际权限以 roles 为准 */
    private String role;
    private Integer creditScore;
    /** active / banned */
    private String status;
    private LocalDateTime createdAt;

    /** 角色集合，来自 user_role 表，不落库到 sys_user */
    @TableField(exist = false)
    private List<String> roles;

    public boolean hasRole(String code) {
        if (roles != null && !roles.isEmpty()) {
            return roles.contains(code);
        }
        // 兜底：未加载 roles 时按旧字段判断
        return "admin".equals(role);
    }

    /** 任一管理角色即可进入管理台 */
    public boolean isAdmin() {
        if (roles != null && !roles.isEmpty()) {
            return roles.contains(Role.DEVICE_ADMIN) || roles.contains(Role.SYS_ADMIN);
        }
        return "admin".equals(role);
    }

    public boolean isSysAdmin() {
        return hasRole(Role.SYS_ADMIN);
    }

    /** 首页：管理身份优先进入统计概览，纯学生进入设备发现 */
    public String homePath() {
        return isAdmin() ? "/admin/dashboard" : "/devices";
    }
}
