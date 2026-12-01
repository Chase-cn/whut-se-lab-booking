package com.whut.labbooking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 幂等键：同一用户同一 key 只允许落一条，(user_id, idem_key) 唯一索引兜底。
 */
@Data
@TableName("idempotency")
public class Idempotency {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long userId;
    private String idemKey;
    private String bizType;
    private Long bizId;
    private LocalDateTime createdAt;
}
