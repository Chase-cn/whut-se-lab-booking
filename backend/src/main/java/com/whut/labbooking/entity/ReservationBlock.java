package com.whut.labbooking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;

/**
 * 时段占用块：唯一索引 (device_id, book_date, block_index) 是并发互斥的唯一保证。
 */
@Data
@TableName("reservation_block")
public class ReservationBlock {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long deviceId;
    private LocalDate bookDate;
    private Integer blockIndex;
    private Long reservationId;
}
