package com.whut.labbooking.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalTime;

@Data
@TableName("slot_template")
public class SlotTemplate {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long deviceId;
    /** 0=周一 .. 6=周日 */
    private Integer weekday;
    private LocalTime startTime;
    private LocalTime endTime;
    private Boolean enabled;
}
