package com.aigicrm.common.util;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【PERSON-PICKER-DELTA-20261208】选人搜索的拼音匹配。口径见变更单第二节第 2 条：
 * 姓名按包含匹配；拼音全拼、首字母按前缀匹配；多音字的每个读音都参与，不挑主读音。
 *
 * <p>用例里的人名都是编的常见姓与名，不是任何真实的人。</p>
 */
class PinyinMatcherTest {

    // ---- 普通姓名：包含、全拼前缀、首字母前缀 ----

    @ParameterizedTest(name = "「{0}」搜 {1} 应命中")
    @CsvSource({
            // 姓名字面包含
            "张三, 张",
            "张三, 三",
            // 全拼前缀
            "张三, zhang",
            "张三, zhangsan",
            "张三, zhangs",
            "张三, zhan",
            "张三, z",
            // 首字母前缀
            "张三, zs",
            // 逐字消费：关键字的一段是某个字读音的开头
            "张三, zhs",
            "张三, zhangs",
            // 大小写不敏感
            "张三, ZHANG",
            "张三, ZS",
            // 三个字、四个字
            "李王五, lww",
            "李王五, liwangwu",
            "欧阳夏丹, oyxd",
            "欧阳夏丹, ouyangxiadan",
    })
    void matchesByNameContainsAndPinyinPrefix(String name, String keyword) {
        assertTrue(PinyinMatcher.matches(name, keyword));
    }

    @ParameterizedTest(name = "「{0}」搜 {1} 不应命中")
    @CsvSource({
            // 不是前缀：名字中间或结尾
            "张三, san",
            "张三, hs",
            "张三, s",
            // 别的姓
            "张三, wang",
            "张三, x",
            "张三, zs2",
            // 比全拼还长
            "张三, zhangsanfeng",
    })
    void rejectsNonPrefixKeywords(String name, String keyword) {
        assertFalse(PinyinMatcher.matches(name, keyword));
    }

    // ---- 多音字：每个读音都算，姓氏读哪个音都搜得到 ----

    @ParameterizedTest(name = "「{0}」搜 {1} 应命中（多音字）")
    @CsvSource({
            "单立青, shan",
            "单立青, slq",
            "单立青, dan",
            "仇英, qiuy",
            "仇英, chouy",
            "曾国权, zeng",
            "曾国权, ceng",
            "曾国权, zgq",
            "曾国权, cgq",
            "解丽, xie",
            "解丽, jie",
            "区明, ou",
            "区明, qu",
            "查良, zha",
            "查良, cha",
            // 名字里的多音字
            "李乐, liyue",
            "李乐, lile",
            "李乐, ly",
    })
    void everyReadingOfAPolyphonicCharacterCounts(String name, String keyword) {
        assertTrue(PinyinMatcher.matches(name, keyword));
    }

    // ---- ü、间隔号、字母数字混排 ----

    @Test
    void ueIsAcceptedBothAsVAndAsU() {
        assertTrue(PinyinMatcher.matches("吕布", "lvbu"));
        assertTrue(PinyinMatcher.matches("吕布", "lubu"));
        assertTrue(PinyinMatcher.matches("吕布", "lv"));
        assertTrue(PinyinMatcher.matches("吕布", "lu"));
        assertTrue(PinyinMatcher.matches("吕布", "lb"));
        assertFalse(PinyinMatcher.matches("吕布", "bu"));
    }

    @Test
    void middleDotTakesNoPlaceInPinyin() {
        assertTrue(PinyinMatcher.matches("阿不都·热合曼", "abudureheman"));
        assertTrue(PinyinMatcher.matches("阿不都·热合曼", "abudou"));
        assertTrue(PinyinMatcher.matches("阿不都·热合曼", "abdr"));
        assertTrue(PinyinMatcher.matches("阿不都·热合曼", "abu"));
        assertTrue(PinyinMatcher.matches("阿不都·热合曼", "热合"));
        assertTrue(PinyinMatcher.matches("阿不都·热合曼", "·"));
    }

    @Test
    void spacesAreIgnoredOnBothSides() {
        assertTrue(PinyinMatcher.matches(" 张 三 ", " z s "));
        assertTrue(PinyinMatcher.matches("张 三", "zhangsan"));
        // 英文名只按字面前缀（每个字母各占一位），没有「首字母缩写」这一说
        assertTrue(PinyinMatcher.matches("Tom Lee", "tomlee"));
        assertTrue(PinyinMatcher.matches("Tom Lee", "toml"));
        assertTrue(PinyinMatcher.matches("Tom Lee", "TO"));
        assertFalse(PinyinMatcher.matches("Tom Lee", "tl"));
        assertFalse(PinyinMatcher.matches("Tom Lee", "lee"));
    }

    @Test
    void lettersAndDigitsAreReadingsOfTheirOwn() {
        // 集成测试的夹具名字就是这个形态
        assertTrue(PinyinMatcher.matches("IT夹具-ab12-张三", "itjiaju"));
        assertTrue(PinyinMatcher.matches("IT夹具-ab12-张三", "itjjab12zs"));
        assertTrue(PinyinMatcher.matches("IT夹具-ab12-张三", "it"));
        // 只按前缀匹配：名字中间的一段搜不到
        assertFalse(PinyinMatcher.matches("IT夹具-ab12-张三", "ab12"));
        assertFalse(PinyinMatcher.matches("IT夹具-ab12-张三", "zs"));
    }

    // ---- 关键字的归一与边界 ----

    @Test
    void blankKeywordMatchesEverything() {
        assertTrue(PinyinMatcher.matches("张三", ""));
        assertTrue(PinyinMatcher.matches("张三", "   "));
        assertTrue(PinyinMatcher.matches(null, ""));
    }

    @Test
    void nullNameNeverMatchesANonBlankKeyword() {
        assertFalse(PinyinMatcher.matches(null, "zs"));
        assertFalse(PinyinMatcher.matches("", "zs"));
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"  ", "张三 ZS "})
    void normalizeKeywordCompactsAndLowercases(String input) {
        String normalized = PinyinMatcher.normalizeKeyword(input);
        assertTrue(normalized.isEmpty() || !normalized.contains(" "));
        assertEquals(normalized, normalized.toLowerCase());
    }

    @Test
    void keywordIsTruncatedToTheLimit() {
        String longKeyword = "z".repeat(PinyinMatcher.MAX_KEYWORD_LENGTH + 10);
        assertEquals(PinyinMatcher.MAX_KEYWORD_LENGTH, PinyinMatcher.normalizeKeyword(longKeyword).length());
    }
}
