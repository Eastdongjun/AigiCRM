package com.aigicrm.architecture;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【2026-12-09】SourceNormalizer 的行为钉。它替架构守卫把 LIT_* 常量还原成字面量, 守卫才能继续断言字面量文本。
 * 2026-12-09 审批域拆分之后常量声明在门面、使用在别的文件(静态引入), 所以除了「同一个文件里声明的常量」这条老规矩,
 * 还要认得「从别的文件静态引入的常量」; 找不到声明它的文件时保持原名, 让守卫变红, 不猜值。
 */
class SourceNormalizerTest {

    @TempDir
    Path root;

    @Test
    void constantsDeclaredInTheSameFileAreStillInlined() throws IOException {
        Path file = write("src/main/java/demo/Same.java", """
                package demo;

                final class Same {
                    static final String LIT_PENDING = "pending";

                    boolean pending(String tab) {
                        return LIT_PENDING.equals(tab);
                    }
                }
                """);
        String text = SourceNormalizer.read(file);
        assertTrue(text.contains("\"pending\".equals(tab)"), "同文件声明的常量要还原成字面量");
        assertFalse(text.contains("LIT_PENDING"), "声明那一行要去掉, 不能留下常量名");
    }

    @Test
    void constantsStaticImportedFromAnotherFileAreInlinedFromTheirDeclaration() throws IOException {
        write("src/main/java/demo/Owner.java", """
                package demo;

                final class Owner {
                    static final String LIT_PENDING = "pending";
                    static final String LIT_MINE = "mine";
                }
                """);
        Path user = write("src/main/java/demo/User.java", """
                package demo;

                import static demo.Owner.LIT_PENDING;

                final class User {
                    boolean pending(String tab) {
                        return LIT_PENDING.equals(tab);
                    }
                }
                """);
        String text = SourceNormalizer.read(user);
        assertTrue(text.contains("\"pending\".equals(tab)"), "静态引入的常量要到声明它的文件里取值, 再还原成字面量");
        assertFalse(text.contains("import static"), "静态引入那一行也要去掉");
    }

    @Test
    void aConstantImportedAcrossTheMainAndTestRootsIsInlined() throws IOException {
        write("src/main/java/demo/Owner.java", """
                package demo;

                final class Owner {
                    static final String LIT_PENDING = "pending";
                }
                """);
        Path user = write("src/test/java/demo/UserTest.java", """
                package demo;

                import static demo.Owner.LIT_PENDING;

                class UserTest {
                    boolean pending(String tab) {
                        return LIT_PENDING.equals(tab);
                    }
                }
                """);
        assertTrue(SourceNormalizer.read(user).contains("\"pending\".equals(tab)"),
                "测试代码引入主代码里的常量: 要到 main 那个源码根里找");
    }

    @Test
    void anImportWhoseOwnerCannotBeFoundKeepsTheName() throws IOException {
        Path user = write("src/main/java/demo/User.java", """
                package demo;

                import static demo.Missing.LIT_PENDING;

                final class User {
                    boolean pending(String tab) {
                        return LIT_PENDING.equals(tab);
                    }
                }
                """);
        assertTrue(SourceNormalizer.read(user).contains("LIT_PENDING.equals(tab)"),
                "找不到声明它的文件: 保持常量名, 让依赖字面量的守卫变红, 不猜值");
    }

    private Path write(String relative, String body) throws IOException {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        return Files.writeString(file, body);
    }
}
