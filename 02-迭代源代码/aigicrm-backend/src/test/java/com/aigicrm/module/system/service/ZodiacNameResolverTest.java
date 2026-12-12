package com.aigicrm.module.system.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 【FABUSHI-DELTA-20261212 C8 · R7c · D12】系统名称里的「{生肖}」按日期换成生肖：年份减 4 对 12 取余，
 * 公历 1 月 1 日换年。用的都是固定日期，不依赖今天。
 */
class ZodiacNameResolverTest {

    /** 十二生肖按年份的顺序：2020 年是鼠年 */
    private static final String CYCLE = "鼠牛虎兔龙蛇马羊猴鸡狗猪";

    @Test
    void zodiacOf_followsTheTwelveYearCycle_fromTheYearOfTheRat() {
        for (int i = 0; i < CYCLE.length(); i++) {
            assertEquals(String.valueOf(CYCLE.charAt(i)), ZodiacNameResolver.zodiacOf(LocalDate.of(2020 + i, 6, 1)),
                    (2020 + i) + " 年的生肖");
        }
    }

    @Test
    void zodiacOf_isTheSameInEarlierAndLaterCycles() {
        assertEquals("鼠", ZodiacNameResolver.zodiacOf(LocalDate.of(1996, 2, 19)), "1996：上一轮的鼠年");
        assertEquals("猪", ZodiacNameResolver.zodiacOf(LocalDate.of(2007, 1, 1)), "2007：上一轮的猪年");
        assertEquals("鼠", ZodiacNameResolver.zodiacOf(LocalDate.of(2032, 1, 1)), "2032：下一轮的鼠年");
        assertEquals("羊", ZodiacNameResolver.zodiacOf(LocalDate.of(2099, 12, 31)), "2099：下一轮的羊年");
    }

    @Test
    void zodiacOf_changesOnJanuaryTheFirst_notAtTheLunarNewYear() {
        assertEquals("马", ZodiacNameResolver.zodiacOf(LocalDate.of(2026, 12, 31)), "2026-12-31 还是马");
        assertEquals("羊", ZodiacNameResolver.zodiacOf(LocalDate.of(2027, 1, 1)), "2027-01-01 就是羊（不看农历）");
    }

    @Test
    void resolve_replacesEveryPlaceholder_andLeavesTheRest() {
        assertEquals("运筹马年", ZodiacNameResolver.resolve("运筹{生肖}年", LocalDate.of(2026, 6, 1)));
        assertEquals("羊年·羊年", ZodiacNameResolver.resolve("{生肖}年·{生肖}年", LocalDate.of(2027, 2, 20)), "出现几次换几次");
    }

    @Test
    void resolve_withoutThePlaceholder_returnsTheTextUnchanged() {
        assertEquals("别的名字", ZodiacNameResolver.resolve("别的名字", LocalDate.of(2027, 1, 1)));
        assertEquals("", ZodiacNameResolver.resolve("", LocalDate.of(2027, 1, 1)));
    }

    @Test
    void resolve_givenNothing_returnsNothing_andDoesNotThrow() {
        assertNull(ZodiacNameResolver.resolve(null, LocalDate.of(2027, 1, 1)));
    }
}
