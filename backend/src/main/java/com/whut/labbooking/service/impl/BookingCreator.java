package com.whut.labbooking.service.impl;

import com.whut.labbooking.entity.Device;
import com.whut.labbooking.entity.Reservation;
import com.whut.labbooking.entity.ReservationBlock;
import com.whut.labbooking.mapper.ReservationBlockMapper;
import com.whut.labbooking.mapper.ReservationMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 创建预约的唯一写入口：独立事务 + 块级唯一索引。
 * 候补自动匹配时逐条尝试，冲突即由唯一索引拒绝并回滚本条，不影响其他人。
 */
@Service
@RequiredArgsConstructor
public class BookingCreator {

    private final ReservationMapper reservationMapper;
    private final ReservationBlockMapper blockMapper;
    private final SlotService slotService;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Reservation create(Long userId, Device device, LocalDate date, List<Integer> blocks,
                              String purpose, int attendees, String source, String initialStatus) {
        Reservation r = new Reservation();
        r.setCode(nextCode(date));
        r.setDeviceId(device.getId());
        r.setUserId(userId);
        r.setBookDate(date);
        r.setStartTime(slotService.blockOf(blocks.get(0)).start());
        r.setEndTime(slotService.blockOf(blocks.get(blocks.size() - 1)).end());
        r.setPurpose(purpose == null ? "" : purpose);
        r.setAttendees(attendees <= 0 ? 1 : attendees);
        r.setStatus(initialStatus);
        r.setSource(source);
        r.setCreatedAt(LocalDateTime.now());
        r.setUpdatedAt(LocalDateTime.now());
        reservationMapper.insert(r);

        for (Integer index : blocks) {
            ReservationBlock block = new ReservationBlock();
            block.setDeviceId(device.getId());
            block.setBookDate(date);
            block.setBlockIndex(index);
            block.setReservationId(r.getId());
            blockMapper.insert(block);
        }
        return r;
    }

    private String nextCode(LocalDate date) {
        return "R" + date.format(DateTimeFormatter.BASIC_ISO_DATE)
                + "-" + ThreadLocalRandom.current().nextInt(1000, 9999);
    }
}
