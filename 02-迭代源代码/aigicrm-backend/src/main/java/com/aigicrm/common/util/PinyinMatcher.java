package com.aigicrm.common.util;

import net.sourceforge.pinyin4j.PinyinHelper;
import net.sourceforge.pinyin4j.format.HanyuPinyinCaseType;
import net.sourceforge.pinyin4j.format.HanyuPinyinOutputFormat;
import net.sourceforge.pinyin4j.format.HanyuPinyinToneType;
import net.sourceforge.pinyin4j.format.HanyuPinyinVCharType;
import net.sourceforge.pinyin4j.format.exception.BadHanyuPinyinOutputFormatCombination;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 姓名与拼音关键字的匹配（选人搜索用）。【PERSON-PICKER-DELTA-20261208】
 *
 * <p>口径（变更单第二节第 2 条）：姓名按包含匹配；拼音按<b>前缀</b>匹配——全拼、首字母、两者混着写都算。
 * 「张三」能被「张」「zhang」「zs」「zhs」搜到，搜不到「san」「hs」。</p>
 *
 * <p>多音字不挑「主读音」：每个字在库里查到的全部读音都参与匹配，所以「单」「仇」「曾」「解」「区」「查」
 * 这些姓氏读哪个音都搜得到，名字里的「乐」「重」「朝」也一样，不需要另维护一张姓氏对照表。</p>
 *
 * <p>拼音的匹配是逐字消费关键字：每个字吃掉一段，这一段必须是这个字某个读音的开头；最后一个字可以只吃半个读音。
 * 所以「zhs」也能搜到「张三」（「张」吃掉 zh，「三」吃掉 s）。</p>
 *
 * <p>拼音在接口里现算、按字缓存（同一个字的读音集合在进程里只查一次），不给人员表加拼音列（变更单 D2）。</p>
 */
public final class PinyinMatcher {

    /** 关键字最长这么多字符，再长的截掉（调用方也会先校验） */
    public static final int MAX_KEYWORD_LENGTH = 32;

    /** 一个字最多考虑这么多条读音，防止极端情况下分支过多 */
    private static final int MAX_READINGS_PER_CHAR = 6;

    private static final HanyuPinyinOutputFormat FORMAT = new HanyuPinyinOutputFormat();

    /** 每个字（按码点）的读音集合；空串表示这个字不占拼音（标点、空格、间隔号） */
    private static final Map<Integer, List<String>> READINGS = new ConcurrentHashMap<>();

    static {
        FORMAT.setCaseType(HanyuPinyinCaseType.LOWERCASE);
        FORMAT.setToneType(HanyuPinyinToneType.WITHOUT_TONE);
        FORMAT.setVCharType(HanyuPinyinVCharType.WITH_V);
    }

    private PinyinMatcher() {
    }

    /** 把用户输入的关键字归一：去掉首尾与中间的空白、转小写；超过长度上限的截断。null 或全是空白返回空串 */
    public static String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return "";
        }
        String compact = keyword.replaceAll("\\s+", "").toLowerCase(Locale.ROOT);
        return compact.length() > MAX_KEYWORD_LENGTH ? compact.substring(0, MAX_KEYWORD_LENGTH) : compact;
    }

    /** 姓名能不能被这个关键字搜到。关键字为空 = 不筛，一律算命中 */
    public static boolean matches(String name, String keyword) {
        String kw = normalizeKeyword(keyword);
        if (kw.isEmpty()) {
            return true;
        }
        if (name == null) {
            return false;
        }
        String compactName = name.replaceAll("\\s+", "");
        if (hasNonAsciiLetterOrDigit(kw)) {
            // 关键字里有汉字、间隔号这类不是英文字母数字的字符：按字面包含匹配（「张」「热合」「·」）
            return compactName.toLowerCase(Locale.ROOT).contains(kw);
        }
        int[] codePoints = compactName.codePoints().toArray();
        return matchesPinyin(codePoints, kw);
    }

    /**
     * 关键字是不是这个姓名「拼音串」的前缀。逐字匹配：每个字至少吃掉关键字的一段（一个字母或几个字母），
     * 吃掉的这一段必须是这个字某个读音的开头；最后一个字可以只吃半个读音。
     * 所以全拼、首字母、两者混着写都算：「zhang」「zs」「zhangs」「zhs」都能搜到「张三」。
     * 从第一个字起依次对，中间不能跳过任何一个字（标点、间隔号除外）。
     */
    static boolean matchesPinyin(int[] codePoints, String keyword) {
        return consume(codePoints, 0, keyword, 0);
    }

    private static boolean consume(int[] codePoints, int i, String keyword, int j) {
        if (j >= keyword.length()) {
            return true;
        }
        if (i >= codePoints.length) {
            return false;
        }
        String rest = keyword.substring(j);
        for (String reading : readings(codePoints[i])) {
            if (reading.isEmpty()) {
                // 不占拼音的字（标点、间隔号）：跳过去接着比
                return consume(codePoints, i + 1, keyword, j);
            }
            int max = Math.min(reading.length(), rest.length());
            for (int k = 1; k <= max; k++) {
                if (reading.startsWith(rest.substring(0, k))
                        && consume(codePoints, i + 1, keyword, j + k)) {
                    return true;
                }
            }
        }
        return false;
    }

    /** 一个字的读音集合（小写、不带声调；ü 记作 v，另外补一条写成 u 的，「吕布」用 lvbu、lubu 都搜得到） */
    static List<String> readings(int codePoint) {
        return READINGS.computeIfAbsent(codePoint, PinyinMatcher::loadReadings);
    }

    private static List<String> loadReadings(int codePoint) {
        LinkedHashSet<String> out = chineseReadingsOf(codePoint);
        if (out.isEmpty()) {
            out.add(fallbackReading(codePoint));
        }
        return List.copyOf(new ArrayList<>(out));
    }

    /** 库里查得到的全部读音（小写、不带声调；ü 写成 v 的再补一条写成 u 的），最多留 MAX_READINGS_PER_CHAR 条 */
    private static LinkedHashSet<String> chineseReadingsOf(int codePoint) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        if (codePoint > Character.MAX_VALUE) {
            return out;
        }
        for (String reading : hanyuReadings((char) codePoint)) {
            if (reading == null || reading.isEmpty()) {
                continue;
            }
            out.add(reading);
            if (reading.indexOf('v') >= 0) {
                out.add(reading.replace('v', 'u'));
            }
        }
        return out.size() > MAX_READINGS_PER_CHAR
                ? out.stream().limit(MAX_READINGS_PER_CHAR).collect(Collectors.toCollection(LinkedHashSet::new))
                : out;
    }

    /** 这个字在拼音库里的读音；不是汉字（或查不到）返回空数组 */
    private static String[] hanyuReadings(char chinese) {
        try {
            String[] readings = PinyinHelper.toHanyuPinyinStringArray(chinese, FORMAT);
            return readings == null ? new String[0] : readings;
        } catch (BadHanyuPinyinOutputFormatCombination e) {
            throw new IllegalStateException("拼音输出格式不合法", e);
        }
    }

    /** 不是汉字时的读音：英文字母、数字各算一个（小写）；标点、间隔号不占拼音 */
    private static String fallbackReading(int codePoint) {
        return Character.isLetterOrDigit(codePoint)
                ? new String(Character.toChars(codePoint)).toLowerCase(Locale.ROOT) : "";
    }

    /** 关键字里只要有一个字符不是英文字母或数字，就不走拼音匹配 */
    private static boolean hasNonAsciiLetterOrDigit(String keyword) {
        for (int i = 0; i < keyword.length(); i++) {
            char c = keyword.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= '0' && c <= '9'))) {
                return true;
            }
        }
        return false;
    }
}
