package com.aigicrm.module.system.service;

import java.time.LocalDate;

/**
 * 【FABUSHI-DELTA-20261212 R7c · D12】系统名称里的「{生肖}」按日期换成当年的生肖。
 *
 * <p>反馈：「系统名字 有必要修改成运筹羊年了。PC 端和微信小程序都改」。名称在「基础设置」里存成「运筹{生肖}年」，
 * 读出来时按当天换成生肖——每年公历 1 月 1 日自己换，以后不用再手改。按公历换年、不看农历（D12），哪一天换年才是确定的。</p>
 *
 * <p>小程序 {@code utils/brand-name.js} 里是同一个算法；改这里要一起改。</p>
 */
public final class ZodiacNameResolver {
    /** 设置值里的占位符 */
    public static final String PLACEHOLDER = "{生肖}";

    /** 子鼠、丑牛、寅虎、卯兔、辰龙、巳蛇、午马、未羊、申猴、酉鸡、戌狗、亥猪 */
    private static final String[] ZODIAC = {"鼠", "牛", "虎", "兔", "龙", "蛇", "马", "羊", "猴", "鸡", "狗", "猪"};

    private ZodiacNameResolver() {
    }

    /** 这一天的生肖，按这一天的公历年份算 */
    public static String zodiacOf(LocalDate date) {
        return ZODIAC[Math.floorMod(date.getYear() - 4, ZODIAC.length)];
    }

    /** 把 text 里的占位符全部换成这一天的生肖。没有占位符的原样返回；空值原样返回，不抛错 */
    public static String resolve(String text, LocalDate date) {
        if (text == null || !text.contains(PLACEHOLDER)) {
            return text;
        }
        return text.replace(PLACEHOLDER, zodiacOf(date));
    }
}
