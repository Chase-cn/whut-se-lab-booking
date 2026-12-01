package com.whut.labbooking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("policy")
public class Policy {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String policyKey;
    private String policyValue;
    private String description;
    private LocalDateTime updatedAt;
}
