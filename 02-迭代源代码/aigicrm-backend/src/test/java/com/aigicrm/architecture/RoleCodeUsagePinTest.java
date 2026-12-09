package com.aigicrm.architecture;

import com.aigicrm.common.enums.RoleCode;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【优化执行计划 S4-2，2026-12-10】角色码判定的单源钉（INV-ROLE-001）：代码拿角色码做判定，必须读 RoleCode 枚举，不散写字面量。
 * 批次 2b 把七处散写的管理员判定换成了枚举，值不变。这一颗钉让以后再散写时在构建期变红，分两层：
 * 一、按判定的写法查，凡是「按角色判断」或「拿角色编码去比」的调用里直接放了字符串字面量的，都算违规；
 *    SQL 语句里按角色码比较也一样（写在 Java 字符串里、用单引号），角色码要用绑定参数传进去；
 * 二、管理员这个角色码的字面量，在主代码里只允许出现在枚举的定义里，另有两处登记过的非判定用途除外。
 * 扫的是去掉注释和文本块之后的代码，说明注释里举例不算。
 */
class RoleCodeUsagePinTest {

    private static final Path BACKEND_ROOT = Paths.get("src/main/java").toAbsolutePath().normalize();
    private static final String ENUM_FILE = "RoleCode.java";

    /** 管理员角色码字面量有登记的用途，都不是判定：文件名对应该行里必须出现的代码 */
    private static final Map<String, String> REGISTERED_USES = Map.of(
            "PermCenterService.java", "userInfo.put(\"admin\", target.hasRole(RoleCode.ADMIN.getCode()))",
            "FabushiBookService.java", "\"管理员删除书目\", \"admin\")");

    /** 按角色判定的写法：调用括号里直接放了字符串字面量；SQL 语句里用单引号写了角色码 */
    private static final Pattern BARE_ROLE_CHECK = Pattern.compile(
            "hasRole\\(\\s*\""
                    + "|getRoleCode\\(\\)\\s*\\.\\s*equals\\(\\s*\""
                    + "|\"[^\"]*\"\\s*\\.\\s*equals\\(\\s*[\\w.]*getRoleCode\\("
                    + "|Objects\\.equals\\(\\s*[\\w.]*getRoleCode\\(\\)\\s*,\\s*\""
                    + "|Objects\\.equals\\(\\s*\"[^\"]*\"\\s*,\\s*[\\w.]*getRoleCode\\("
                    + "|role_code\\s*=\\s*'"
                    + "|role_code\\s+[iI][nN]\\s*\\(\\s*'");

    /**
     * 一次匹配一个记号：文本块、字符串、字符、行注释、块注释。字符串排在注释前面，字符串里的两个斜杠不会被当成注释。
     */
    private static final Pattern TOKEN = Pattern.compile(
            "\"\"\"[\\s\\S]*?\"\"\""
                    + "|\"(?:[^\"\\\\\n]|\\\\.)*\""
                    + "|'(?:[^'\\\\\n]|\\\\.)*'"
                    + "|//[^\\n]*"
                    + "|/\\*[\\s\\S]*?\\*/");

    private interface LineTest {
        boolean matches(String fileName, String line);
    }

    @Test
    void roleChecks_mustNotCompareAgainstStringLiterals() throws IOException {
        List<String> violations = linesWhere((name, line) -> BARE_ROLE_CHECK.matcher(line).find());
        assertTrue(violations.isEmpty(),
                "INV-ROLE-001 违规，按角色判定时散写了角色码字面量: " + violations
                        + " —— 改读 RoleCode 枚举的 getCode（SQL 里改成绑定参数），新的角色码先在枚举里登记");
    }

    @Test
    void adminRoleCodeLiteral_livesOnlyInTheEnum() throws IOException {
        String literal = "\"" + RoleCode.ADMIN.getCode() + "\"";
        // 正向用例：扫描确实读得到枚举的定义（读不到文件的时候下面两条断言会空过）
        List<String> definitions = linesWhere((name, line) -> name.equals(ENUM_FILE) && line.contains(literal));
        assertEquals(1, definitions.size(), "枚举定义里应恰好一行写着管理员角色码，实际: " + definitions);

        List<String> violations = linesWhere((name, line) ->
                !name.equals(ENUM_FILE) && line.contains(literal) && !isRegisteredUse(name, line));
        assertTrue(violations.isEmpty(),
                "INV-ROLE-001 违规，主代码里散写了管理员角色码字面量: " + violations
                        + " —— 判定改读 RoleCode 枚举，确属别的用途就登记到 REGISTERED_USES 并写明");

        // 登记过的用途要还在、且只在一行里：代码挪走了，登记就得跟着撤
        Map<String, Integer> seen = new HashMap<>();
        linesWhere(RoleCodeUsagePinTest::isRegisteredUse).forEach(hit -> {
            String name = hit.substring(0, hit.indexOf(':'));
            seen.merge(name, 1, Integer::sum);
        });
        assertEquals(REGISTERED_USES.keySet(), seen.keySet(), "登记的用途与实际还在的对不上: " + seen);
        REGISTERED_USES.forEach((name, code) -> assertEquals(1, seen.get(name), name + " 里登记的用途应恰好一行"));
    }

    @Test
    void stripping_keepsCodeAndLineNumbers_butDropsCommentsAndTextBlocks() {
        String source = ""
                + "a(\"//不是注释\"); // hasRole(\"x\")\n"
                + "/* 块注释\n   还在块注释里 */ b();\n"
                + "String t = \"\"\"\nhasRole(\"y\")\n\"\"\";\n"
                + "char slash = '/'; d();\n";
        String code = codeOnly(source);
        List<String> lines = code.lines().toList();
        assertEquals(source.length(), code.length(), "替换成等长的空格");
        assertEquals(source.lines().count(), code.lines().count(), "行数不变");
        assertTrue(code.contains("a(\"//不是注释\");") && code.contains("char slash = '/'; d();"),
                "代码和字符串、字符字面量原样保留: " + code);
        assertTrue(code.contains("b();"), "块注释前后的代码保留: " + code);
        assertEquals("String t =", lines.get(3).strip(), "文本块之前是代码，文本块本身被抹掉");
        assertEquals(";", lines.get(5).strip(), "文本块之后是代码，文本块本身被抹掉");
        assertFalse(code.contains("hasRole"), "注释和文本块里的内容应被抹掉: " + code);
    }

    private static boolean isRegisteredUse(String fileName, String line) {
        String code = REGISTERED_USES.get(fileName);
        return code != null && line.contains(code);
    }

    /** 扫主代码的每一行（去掉注释和文本块之后），返回命中的「文件名:行号」 */
    private static List<String> linesWhere(LineTest test) throws IOException {
        List<String> hits = new ArrayList<>();
        try (Stream<Path> files = Files.walk(BACKEND_ROOT.resolve("com/aigicrm"))) {
            for (Path file : files.filter(Files::isRegularFile).filter(f -> f.toString().endsWith(".java")).toList()) {
                List<String> lines = codeOnly(file).lines().toList();
                for (int i = 0; i < lines.size(); i++) {
                    if (test.matches(file.getFileName().toString(), lines.get(i))) {
                        hits.add(file.getFileName() + ":" + (i + 1));
                    }
                }
            }
        }
        return hits;
    }

    private static String codeOnly(Path file) throws IOException {
        return codeOnly(Files.readString(file, StandardCharsets.UTF_8));
    }

    /** 注释和文本块换成等长的空格（换行保留，行号不变），字符串和字符字面量原样保留 */
    private static String codeOnly(String source) {
        Matcher token = TOKEN.matcher(source);
        StringBuilder out = new StringBuilder(source.length());
        int copiedUpTo = 0;
        while (token.find()) {
            out.append(source, copiedUpTo, token.start());
            String text = token.group();
            boolean dropped = text.startsWith("/") || text.startsWith("\"\"\"");
            out.append(dropped ? blanks(text) : text);
            copiedUpTo = token.end();
        }
        return out.append(source, copiedUpTo, source.length()).toString();
    }

    private static String blanks(String text) {
        return text.replaceAll("[^\n]", " ");
    }
}
