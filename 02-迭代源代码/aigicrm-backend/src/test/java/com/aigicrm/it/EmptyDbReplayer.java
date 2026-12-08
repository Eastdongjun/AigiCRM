package com.aigicrm.it;

import org.testcontainers.containers.Container;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;
import org.testcontainers.utility.MountableFile;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 【QUALITY-BASE-DELTA-20261208 S2】空库重放：把仓库里的迁移链在一支空库上从头跑一遍。
 *
 * <p>口径与 {@code scripts/replay-empty-db.sh}、CI 的空库重放任务一致：</p>
 * <ul>
 *   <li>镜像与开关照搬 {@code deploy-db.sh}：{@code flyway/flyway:9.22.3-alpine}、
 *       {@code -validateMigrationNaming=true -baselineOnMigrate=true}，生产就是这么跑迁移的。</li>
 *   <li>重放集 = 迁移目录顶层的全部 .sql。V2～V11 这 10 支早已归档（效果并进了 V1 基线），排除规则留着只为防它们被加回来；
 *       macOS 的 {@code ._} 附属文件与工具状态目录不参与。</li>
 *   <li>先拷一份干净的到临时目录再交给迁移容器，不直接挂源码目录。</li>
 * </ul>
 *
 * <p>迁移容器里的口令经环境变量传入，不进进程参数。</p>
 */
final class EmptyDbReplayer {

    private static final Pattern RETIRED = Pattern.compile("^V(?:[2-9]|10|11)__.*\\.sql$");
    private static final Pattern VERSIONED = Pattern.compile("^V([0-9.]+)__.*\\.sql$");

    private EmptyDbReplayer() {
    }

    static void replay(ItEnvironment env) {
        Path source = env.mainResources().resolve("db/migration");
        if (!Files.isDirectory(source)) {
            throw new IllegalStateException("找不到迁移目录：" + source);
        }
        Staged staged = stage(source, env.workDir().resolve("migrations"));
        runFlyway(env, staged.dir(), staged.dir().resolve(staged.names().get(0)), List.of());
        env.recordStagedVersions(staged.versions());
        System.out.println("[真库集成测试] 空库重放完成：" + staged.names().size() + " 支迁移，取数方式=" + env.mode());
    }

    /**
     * 【MIGRATION-CHAIN-GAP-DELTA-20261208】把一支迁移换个版本号、在已经重放完的库上再跑一遍——验「对象已经在了就跳过」。
     *
     * <p>重放集里只有这一支：库里其余已应用的版本在这里都找不到，所以照 {@code deploy-db.sh} 的做法
     * 忽略「已应用但本地没有」的版本，否则迁移工具一上来就会校验失败。</p>
     *
     * @return 迁移工具的输出（失败时直接抛异常）
     */
    static String rerunAlone(ItEnvironment env, Path migration, String fakeVersion) {
        Path dir = env.workDir().resolve("rerun-" + fakeVersion);
        Path file = dir.resolve("V" + fakeVersion + "__rerun_probe.sql");
        try {
            Files.createDirectories(dir);
            Files.copy(migration, file, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new UncheckedIOException("准备重跑用的迁移副本失败：" + migration, e);
        }
        return runFlyway(env, dir, file, List.of("-ignoreMigrationPatterns=*:missing"));
    }

    /** 把要跑的迁移拷到仓库之外的临时目录，顺序固定 */
    private static Staged stage(Path source, Path target) {
        List<String> names = new ArrayList<>();
        try (Stream<Path> files = Files.list(source)) {
            files.filter(Files::isRegularFile)
                    .map(path -> path.getFileName().toString())
                    .filter(name -> name.endsWith(".sql"))
                    .filter(name -> !name.startsWith("."))
                    .filter(name -> !RETIRED.matcher(name).matches())
                    .sorted()
                    .forEach(names::add);
            Files.createDirectories(target);
            for (String name : names) {
                Files.copy(source.resolve(name), target.resolve(name), StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("准备重放集失败：" + source, e);
        }
        if (names.isEmpty()) {
            throw new IllegalStateException("迁移目录里没有可重放的 .sql：" + source);
        }
        Set<String> versions = new LinkedHashSet<>();
        for (String name : names) {
            java.util.regex.Matcher matcher = VERSIONED.matcher(name);
            if (matcher.matches()) {
                versions.add(matcher.group(1));
            }
        }
        return new Staged(target, List.copyOf(names), Set.copyOf(versions));
    }

    /** 起一个迁移容器，对库执行 migrate。readyFile 是拷进容器的第一支迁移：容器不监听端口，以「它已经在了」为就绪 */
    private static String runFlyway(ItEnvironment env, Path dir, Path readyFile, List<String> extraArgs) {
        try (GenericContainer<?> flyway = new GenericContainer<>(DockerImageName.parse(ItEnvironment.FLYWAY_IMAGE))) {
            flyway.withNetwork(env.network())
                    .withCreateContainerCmdModifier(cmd -> cmd.withEntrypoint("tail").withCmd("-f", "/dev/null"))
                    .withCopyFileToContainer(MountableFile.forHostPath(dir.toString()), "/flyway/sql")
                    .withEnv("FLYWAY_URL", "jdbc:mysql://" + ItEnvironment.MYSQL_ALIAS + ":3306/" + ItEnvironment.DATABASE
                            + "?characterEncoding=UTF-8&connectionCollation=utf8mb4_general_ci&useSSL=false&allowPublicKeyRetrieval=true")
                    .withEnv("FLYWAY_USER", "root")
                    .withEnv("FLYWAY_PASSWORD", env.rootPassword())
                    .withEnv("FLYWAY_CONNECT_RETRIES", "30")
                    .withEnv("FLYWAY_VALIDATE_MIGRATION_NAMING", "true")
                    .withEnv("FLYWAY_BASELINE_ON_MIGRATE", "true")
                    .waitingFor(Wait.forSuccessfulCommand("test -f /flyway/sql/" + readyFile.getFileName()))
                    .withStartupTimeout(Duration.ofMinutes(3));
            flyway.start();
            Container.ExecResult result;
            // 容器里的可执行文件叫 flyway，第一个参数是子命令
            String[] command = new String[2 + extraArgs.size()];
            command[0] = "flyway";
            command[1] = "migrate";
            for (int i = 0; i < extraArgs.size(); i++) {
                command[i + 2] = extraArgs.get(i);
            }
            try {
                result = flyway.execInContainer(command);
            } catch (IOException e) {
                throw new UncheckedIOException("迁移容器里执行 migrate 失败", e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException("迁移容器里执行 migrate 被打断", e);
            }
            String output = result.getStdout() + result.getStderr();
            System.out.println("[真库集成测试] flyway migrate 退出码 " + result.getExitCode());
            System.out.println(output);
            if (result.getExitCode() != 0) {
                throw new IllegalStateException("迁移失败：flyway migrate 退出码 " + result.getExitCode()
                        + "（完整输出见上方）");
            }
            return output;
        }
    }

    private record Staged(Path dir, List<String> names, Set<String> versions) {
    }
}
