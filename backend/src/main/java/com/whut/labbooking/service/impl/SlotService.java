package com.whut.labbooking.service.impl;

import com.whut.labbooking.common.BizException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 时段离散化：把一天切成固定长度的块（默认 30 分钟），
 * 预约即抢占一组块；并发冲突由 reservation_block 的唯一索引兜底。
 */
@Service
public class SlotService {

    private final int blockMinutes;
    private final LocalTime openTime;
    private final LocalTime closeTime;

    public SlotService(@Value("${app.window.block-minutes:30}") int blockMinutes,
                       @Value("${app.window.open-hour:8}") int openHour,
                       @Value("${app.window.close-hour:22}") int closeHour) {
        this.blockMinutes = blockMinutes;
        this.openTime = LocalTime.of(openHour, 0);
        this.closeTime = LocalTime.of(closeHour, 0);
    }

    public record Block(int index, LocalTime start, LocalTime end) {
        public String label() {
            return String.format("%s-%s", start, end);
        }
    }

    public int blockMinutes() {
        return blockMinutes;
    }

    public int totalBlocks() {
        return (int) (java.time.Duration.between(openTime, closeTime).toMinutes() / blockMinutes);
    }

    public List<Block> blocksOf(LocalDate date) {
        List<Block> list = new ArrayList<>(totalBlocks());
        for (int i = 0; i < totalBlocks(); i++) {
            LocalTime s = openTime.plusMinutes((long) i * blockMinutes);
            list.add(new Block(i, s, s.plusMinutes(blockMinutes)));
        }
        return list;
    }

    public Block blockOf(int index) {
        if (index < 0 || index >= totalBlocks()) {
            throw BizException.badRequest("时段序号越界：" + index);
        }
        LocalTime s = openTime.plusMinutes((long) index * blockMinutes);
        return new Block(index, s, s.plusMinutes(blockMinutes));
    }

    public void validate(List<Integer> indexes) {
        if (indexes == null || indexes.isEmpty()) {
            throw BizException.badRequest("请至少选择一个时段");
        }
        if (indexes.size() > 16) {
            throw BizException.badRequest("单次最多预约 8 小时（16 个时段）");
        }
        for (int i : indexes) {
            if (i < 0 || i >= totalBlocks()) {
                throw BizException.badRequest("存在非法时段序号：" + i);
            }
        }
    }

    /** 由当天时刻反推块序号（如 08:30 → 1），用于候补记录还原时段。 */
    public int indexOf(LocalTime time) {
        return (int) (java.time.Duration.between(openTime, time).toMinutes() / blockMinutes);
    }

    public LocalDateTime startOf(LocalDate date, int blockIndex) {
        return LocalDateTime.of(date, openTime.plusMinutes((long) blockIndex * blockMinutes));
    }

    public LocalDateTime endOf(LocalDate date, int blockIndex) {
        return startOf(date, blockIndex).plusMinutes(blockMinutes);
    }
}
