package com.whut.labbooking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

@Data
@TableName("user_role")
public class UserRole {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String roleCode;

    public UserRole() {
    }

    public UserRole(Long userId, String roleCode) {
        this.userId = userId;
        this.roleCode = roleCode;
    }
}
