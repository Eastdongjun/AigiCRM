package com.aigicrm.architecture;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Test-only source normalizer for P0-5 batch A (Sonar java:S1192).
 * Architecture guards assert on source substrings; after duplicated literals are
 * extracted into LIT_* constants, normalize those constants back to their literal
 * values so the guards keep checking the same semantic patterns.
 *
 * <p>【2026-12-09】A constant may be declared in another file and pulled in with
 * {@code import static pkg.Owner.LIT_X;} (the approval split keeps the shared LIT_ constants on
 * the facade and static-imports them into the collaborators). Such imports are resolved from the
 * declaring source file: same source root first, then its sibling main/test root. An import whose
 * owner cannot be found is left as a name on purpose, so the guard fails loudly instead of
 * matching a guessed value.</p>
 */
final class SourceNormalizer {

    private static final Pattern CONST = Pattern.compile(
            "(?:private\\s+|public\\s+|protected\\s+)?(?:static\\s+)?(?:final\\s+)?String\\s+"
                    + "(LIT_[A-Za-z0-9_]+)\\s*=\\s*\"((?:[^\"\\\\]|\\\\.)*)\"\\s*;");

    /** {@code import static 包名.类名.LIT_名字;} —— 只认 LIT_ 开头的常量, 与 CONST 同一个范围 */
    private static final Pattern STATIC_LIT_IMPORT = Pattern.compile(
            "^import\\s+static\\s+([\\w.]+)\\.(LIT_[A-Za-z0-9_]+)\\s*;\\R?", Pattern.MULTILINE);

    private static final String[] ROOT_MARKERS = {"/src/main/java", "/src/test/java"};
    private static final String[] ROOT_KINDS = {"main", "test"};

    /**
     * 一次匹配一个记号：文本块、字符串、字符、行注释、块注释。字符串排在注释前面，字符串里的两个斜杠不会被当成注释。
     */
    private static final Pattern TOKEN = Pattern.compile(
            "\"\"\"[\\s\\S]*?\"\"\""
                    + "|\"(?:[^\"\\\\\n]|\\\\.)*\""
                    + "|'(?:[^'\\\\\n]|\\\\.)*'"
                    + "|//[^\\n]*"
                    + "|/\\*[\\s\\S]*?\\*/");

    private SourceNormalizer() {
    }

    /** 注释和文本块换成等长的空格（换行保留，行号不变），字符串和字符字面量原样保留。源码钉按它扫，说明注释里举例不算。 */
    static String withoutComments(String source) {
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
        return text.replaceAll("[^\\n]", " ");
    }

    static String read(Path path) throws IOException {
        String text = Files.readString(path);
        Map<String, String> consts = new LinkedHashMap<>();
        collect(text, consts);
        Matcher imp = STATIC_LIT_IMPORT.matcher(text);
        while (imp.find()) {
            String name = imp.group(2);
            if (consts.containsKey(name)) {
                continue; // 本文件自己声明的优先
            }
            Path owner = ownerSource(path, imp.group(1));
            if (owner == null) {
                continue;
            }
            Map<String, String> imported = new LinkedHashMap<>();
            collect(Files.readString(owner), imported);
            if (imported.containsKey(name)) {
                consts.put(name, imported.get(name));
            }
        }
        text = CONST.matcher(text).replaceAll("");
        text = STATIC_LIT_IMPORT.matcher(text).replaceAll("");
        for (Map.Entry<String, String> e : consts.entrySet()) {
            text = text.replaceAll("\\b" + Pattern.quote(e.getKey()) + "\\b",
                    Matcher.quoteReplacement("\"" + e.getValue() + "\""));
        }
        return text;
    }

    private static void collect(String text, Map<String, String> consts) {
        Matcher m = CONST.matcher(text);
        while (m.find()) {
            consts.putIfAbsent(m.group(1), m.group(2));
        }
    }

    /** 声明这个常量的源文件: 认不出源码根、或文件不在, 返回 null */
    private static Path ownerSource(Path path, String ownerClass) {
        Path root = sourceRoot(path);
        if (root == null) {
            return null;
        }
        String relative = ownerClass.replace('.', '/') + ".java";
        Path direct = root.resolve(relative);
        if (Files.isRegularFile(direct)) {
            return direct;
        }
        Path srcDir = root.getParent().getParent(); // 源码根是 …/src/<main|test>/java, 上一级的上一级才是 src
        for (String kind : ROOT_KINDS) { // 测试代码引入主代码里的常量(或反过来): 到另一边那个源码根里找
            Path sibling = srcDir.resolve(kind).resolve("java").resolve(relative);
            if (Files.isRegularFile(sibling)) {
                return sibling;
            }
        }
        return null;
    }

    /** 被读文件所在的源码根(…/src/main/java 或 …/src/test/java); 认不出返回 null */
    private static Path sourceRoot(Path path) {
        String full = path.toAbsolutePath().normalize().toString().replace('\\', '/');
        for (String marker : ROOT_MARKERS) {
            int at = full.indexOf(marker + "/");
            if (at >= 0) {
                return Path.of(full.substring(0, at + marker.length()));
            }
        }
        return null;
    }
}
