package com.whut.labbooking;

import com.whut.labbooking.common.BizException;
import com.whut.labbooking.service.impl.SlotService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 时段离散化规则单测：块划分、越界、数量上限、时间换算。
 * 覆盖 FR-04 的"时段合法性"判定（BookingRules 依赖本类）。
 */
class SlotServiceTest {

    private final SlotService slots = new SlotService(30, 8, 22);

    @Test
    @DisplayName("08:00-22:00 按 30 分钟切成 28 块")
    void totalBlocks() {
        assertEquals(28, slots.totalBlocks());
        assertEquals(30, slots.blockMinutes());
    }

    @Test
    @DisplayName("首块 08:00-08:30，末块 21:30-22:00")
    void blocksOfBoundary() {
        List<SlotService.Block> blocks = slots.blocksOf(LocalDate.of(2026, 12, 15));
        assertEquals(28, blocks.size());
        assertEquals(LocalTime.of(8, 0), blocks.get(0).start());
        assertEquals(LocalTime.of(8, 30), blocks.get(0).end());
        assertEquals(LocalTime.of(21, 30), blocks.get(27).start());
        assertEquals(LocalTime.of(22, 0), blocks.get(27).end());
        assertEquals("08:00-08:30", blocks.get(0).label());
    }

    @Test
    @DisplayName("块序号越界抛 400")
    void blockOfOutOfRange() {
        BizException e1 = assertThrows(BizException.class, () -> slots.blockOf(-1));
        BizException e2 = assertThrows(BizException.class, () -> slots.blockOf(28));
        assertEquals(400, e1.getCode());
        assertTrue(e1.getMessage().contains("越界"));
        assertTrue(e2.getMessage().contains("越界"));
    }

    @Test
    @DisplayName("空选择 / 超过 16 块 / 非法序号 均被拒绝")
    void validateRejectsIllegal() {
        assertThrows(BizException.class, () -> slots.validate(List.of()));
        assertThrows(BizException.class, () -> slots.validate(null));
        assertThrows(BizException.class, () -> slots.validate(List.of(0, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16)));
        BizException e = assertThrows(BizException.class, () -> slots.validate(List.of(0, 99)));
        assertTrue(e.getMessage().contains("非法时段序号"));
    }

    @Test
    @DisplayName("合法块集合通过校验")
    void validateAcceptsLegal() {
        assertDoesNotThrow(() -> slots.validate(List.of(0)));
        assertDoesNotThrow(() -> slots.validate(List.of(0, 1, 2, 3, 4, 5, 6, 7)));
    }

    @Test
    @DisplayName("时刻与块序号互相换算")
    void indexAndStartOf() {
        assertEquals(0, slots.indexOf(LocalTime.of(8, 0)));
        assertEquals(1, slots.indexOf(LocalTime.of(8, 30)));
        assertEquals(27, slots.indexOf(LocalTime.of(21, 30)));
        LocalDate d = LocalDate.of(2026, 12, 15);
        assertEquals(LocalTime.of(9, 0), slots.startOf(d, 2).toLocalTime());
        assertEquals(LocalTime.of(9, 30), slots.endOf(d, 2).toLocalTime());
    }
}
