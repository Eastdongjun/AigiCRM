package com.aigicrm.architecture;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【2026-12-10】测试类的安全上下文清理钉。
 *
 * <p>背景：12-10 推送之后 CI 的后端作业红过一次。surefire 在同一个线程里接连跑所有测试类，
 * 某个类往上下文里放过登录身份又没清，后面的类读到的就是它留下的身份。依赖「当前没有登录身份」的用例
 * （例如统计查询「无身份 = 不过滤」那一类）因此变红。那一次本机是绿的，因为本机上用例类的执行顺序不一样。</p>
 *
 * <p>规则：测试源码（去掉注释之后）里出现「往上下文里放一个身份」的写法的文件，必须同时出现「清掉」的写法
 * （整段清空，或换上另一个上下文）。放进去的是 null 不算放身份。扫的是测试代码，主代码不在此列。</p>
 */
class SecurityContextCleanupPinTest {

    private static final Path TEST_ROOT = Paths.get("src/test/java").toAbsolutePath().normalize();
    private static final String OWN_FILE = "SecurityContextCleanupPinTest.java";

    /** 往上下文里放一个身份：参数不是 null */
    private static final Pattern PUTS_IDENTITY = Pattern.compile(
            "SecurityContextHolder\\s*\\.\\s*getContext\\(\\)\\s*\\.\\s*setAuthentication\\(\\s*(?!null\\s*\\))");

    /** 清掉：整段清空，或换上另一个上下文 */
    private static final Pattern CLEARS = Pattern.compile(
            "SecurityContextHolder\\s*\\.\\s*(?:clearContext\\(\\)|setContext\\()");

    @Test
    void testClasses_thatPutAnIdentityOnTheContext_mustClearItToo() throws IOException {
        List<String> putting = new ArrayList<>();
        List<String> leaking = new ArrayList<>();
        try (Stream<Path> files = Files.walk(TEST_ROOT.resolve("com/aigicrm"))) {
            for (Path file : files.filter(Files::isRegularFile)
                    .filter(f -> f.toString().endsWith(".java"))
                    .filter(f -> !f.getFileName().toString().equals(OWN_FILE)).toList()) {
                String source = Files.readString(file, StandardCharsets.UTF_8);
                if (PUTS_IDENTITY.matcher(SourceNormalizer.withoutComments(source)).find()) {
                    putting.add(file.getFileName().toString());
                }
                // 判断只写在 leaksIdentity 一处：下面的正反例走的也是它，判断被改坏时正反例会红
                if (leaksIdentity(source)) {
                    leaking.add(file.getFileName().toString());
                }
            }
        }
        // 正向用例：扫描确实读得到往上下文里放身份的测试类（路径不对的时候下面两条断言会空过）
        assertTrue(putting.size() >= 10, "应能扫到多个往上下文里放身份的测试类，实际只有: " + putting);
        assertTrue(leaking.isEmpty(),
                "这些测试类往安全上下文里放了登录身份却没有清掉，身份会留给后面跑的测试类: " + leaking
                        + " —— 加一个 @AfterEach 方法把上下文清空（或换成空上下文）");
    }

    /** 扫描规则自己的正反例：注释里写的不算，放 null 不算放身份 */
    @Test
    void scanner_flagsIdentityWithoutClear_onlyInCode() {
        assertTrue(leaksIdentity("void a() { " + put("auth") + " }"), "放了身份、没有清：应判为泄漏");
        assertFalse(leaksIdentity("void a() { " + put("auth") + " }\nvoid b() { SecurityContextHolder.clearContext(); }"),
                "放了身份、也清了：应判为合规");
        assertFalse(leaksIdentity("void a() { " + put("null") + " }"), "放的是 null：不算放身份");
        assertFalse(leaksIdentity("// " + put("auth")), "只在注释里出现：不算");
        assertTrue(leaksIdentity("void a() { " + put("auth") + " } // SecurityContextHolder.clearContext()"),
                "清理只写在注释里：仍应判为泄漏");
        assertFalse(leaksIdentity("void a() { " + put("auth") + " }\nvoid b() { SecurityContextHolder.setContext(other); }"),
                "换上另一个上下文：算清了");
    }

    private static String put(String argument) {
        return "SecurityContextHolder.getContext().setAuthentication(" + argument + ");";
    }

    /** 这段源码往上下文里放了一个身份，又没有清掉；注释里写的不算 */
    static boolean leaksIdentity(String source) {
        String code = SourceNormalizer.withoutComments(source);
        return PUTS_IDENTITY.matcher(code).find() && !CLEARS.matcher(code).find();
    }
}
