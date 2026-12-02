package com.whut.labbooking.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.whut.labbooking.entity.ReservationBlock;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Mapper
public interface ReservationBlockMapper extends BaseMapper<ReservationBlock> {

    /** 设备在时间范围内的占用块统计：用于利用率报表。 */
    @Select("""
            SELECT device_id AS deviceId, COUNT(*) AS blocks
            FROM reservation_block
            WHERE book_date BETWEEN #{from} AND #{to}
            GROUP BY device_id
            """)
    List<Map<String, Object>> countBlocksByDevice(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** 时段热度：按块序号统计被占用次数，用于找高峰时段。 */
    @Select("""
            SELECT block_index AS blockIndex, COUNT(*) AS cnt
            FROM reservation_block
            WHERE book_date BETWEEN #{from} AND #{to}
            GROUP BY block_index
            ORDER BY block_index
            """)
    List<Map<String, Object>> countBlocksByIndex(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** 设备 × 时段热度矩阵：一行一个 (设备, 时段) 组合及其占用次数。 */
    @Select("""
            SELECT device_id AS deviceId, block_index AS blockIndex, COUNT(*) AS cnt
            FROM reservation_block
            WHERE book_date BETWEEN #{from} AND #{to}
            GROUP BY device_id, block_index
            """)
    List<Map<String, Object>> countDeviceBlockMatrix(@Param("from") LocalDate from, @Param("to") LocalDate to);
}
