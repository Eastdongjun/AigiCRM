package com.aigicrm.it;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.Network;
import org.testcontainers.mysql.MySQLContainer;
import org.testcontainers.utility.DockerImageName;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Comparator;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 【QUALITY-BASE-DELTA-20261208 S2】真库集成测试的环境：每个测试进程起一次，所有 {@code *IT} 共用。
 *
 * <p>按生产的样子搭，差别只在「数据从哪来」：</p>
 * <ul>
 *   <li>库：{@code mysql:8.0}，服务端字符集与排序规则取生产现值（utf8mb4 / utf8mb4_general_ci）。
 *       MySQL 8 默认的 0900_ai_ci 会让字面量比较报 Illegal mix of collations，按默认值建库测不出生产的行为。</li>
 *   <li>迁移：与 {@code deploy-db.sh} 同一个 {@code flyway/flyway:9.22.3-alpine} 镜像、同样的开关。</li>
 *   <li>应用连库的账号：与生产同名的 {@code aigicrm_app}，只授增删改查（2026-08-08 最小权限口径）。
 *       应用在测试里跑的 SQL 受和生产一样的权限约束。</li>
 *   <li>缓存：容器化的 Redis。</li>
 * </ul>
 *
 * <p>两种取数方式由环境变量 {@code AIGI_IT_MODE} 选，<b>不设就是空库</b>——CI 忘了设也碰不到任何真实数据：</p>
 * <ul>
 *   <li>{@code empty}：重放仓库里的迁移链建库，没有任何业务数据。</li>
 *   <li>{@code prodcopy}：装入本机留存的生产副本，再跑还没上线的迁移（只在本机用，副本不进仓库）。</li>
 * </ul>
 *
 * <p>库起不来是红，不是跳过：这里的任何一步失败都抛异常，让继承 {@link AbstractRealDbIT} 的用例全部失败。</p>
 */
final class ItEnvironment {

    static final String MYSQL_IMAGE = "mysql:8.0";
    static final String REDIS_IMAGE = "redis:7-alpine";
    static final String FLYWAY_IMAGE = "flyway/flyway:9.22.3-alpine";

    /** 库名取生产现值（最早叫 ycmn，一直没改） */
    static final String DATABASE = "ycmn";

    /** 应用连库用的账号，与生产同名 */
    static final String APP_USER = "aigicrm_app";

    /** 容器网络里 MySQL 的别名，迁移容器经它连库 */
    static final String MYSQL_ALIAS = "it-mysql";

    private static volatile ItEnvironment instance;
    private static volatile RuntimeException failure;

    private final Mode mode;
    private final Path mainResources;
    private final Path workDir;
    private final String rootPassword = UUID.randomUUID().toString();
    private final String appPassword = UUID.randomUUID().toString();

    private Network network;
    private MySQLContainer mysql;
    private GenericContainer<?> redis;
    private JdbcTemplate admin;
    private Set<String> stagedVersions = Set.of();
    private Set<String> appliedVersions = Set.of();

    private ItEnvironment() {
        this.mode = Mode.fromEnv();
        this.mainResources = locateMainResources();
        this.workDir = createWorkDir();
        try {
            this.network = Network.newNetwork();
            this.mysql = startMysql();
            this.redis = startRedis();
            this.admin = new JdbcTemplate(new DriverManagerDataSource(adminJdbcUrl(), "root", rootPassword));
            prepareDatabase();
            // 【2026-12-29】空库重放会把 V2026.12.28.1 写的 perm.read.*=new 一并带上，而现有 ItFixtures 仍只写旧表
            // role_perm_scope（含 * * 通配/自定义组织等旧轨语义）→ 真库集成测试统一显式切回旧轨读取，保持夹具契约；
            // 单轨新引擎的行为由 KernelScopeTest/PermCenterGrantServiceTest 与测试服 reconcile 覆盖。
            admin.update("UPDATE sys_config SET config_value = 'old' WHERE config_key LIKE 'perm.read.%'");
            loadAppliedVersions();
            createAppUser();
            verifyAppUserCanConnect();
        } catch (RuntimeException | Error e) {
            close();
            throw new IllegalStateException("真库集成测试的环境起不来（库起不来是红，不是跳过；取数方式=" + mode + "）", e);
        }
    }

    /** 第一次调用时把环境起好；起过一次失败之后，后面的用例拿到的是同一个失败原因，不会再试。 */
    static ItEnvironment get() {
        ItEnvironment env = instance;
        if (env == null) {
            synchronized (ItEnvironment.class) {
                env = instance;
                if (env == null) {
                    if (failure != null) {
                        throw failure;
                    }
                    try {
                        env = new ItEnvironment();
                    } catch (RuntimeException e) {
                        failure = e;
                        throw e;
                    }
                    instance = env;
                }
            }
        }
        return env;
    }

    Mode mode() {
        return mode;
    }

    Path mainResources() {
        return mainResources;
    }

    /** 本次运行的临时目录（在仓库之外），进程退出时删除 */
    Path workDir() {
        return workDir;
    }

    Network network() {
        return network;
    }

    /** 迁移容器连库用的口令（每次运行随机生成，不打印） */
    String rootPassword() {
        return rootPassword;
    }

    String dbHost() {
        return mysql.getHost();
    }

    int dbPort() {
        return mysql.getMappedPort(3306);
    }

    String dbName() {
        return DATABASE;
    }

    String dbUser() {
        return APP_USER;
    }

    String dbPassword() {
        return appPassword;
    }

    String redisHost() {
        return redis.getHost();
    }

    int redisPort() {
        return redis.getMappedPort(6379);
    }

    Path uploadDir() {
        return workDir.resolve("uploads");
    }

    Path exportDir() {
        return workDir.resolve("exports");
    }

    /** 缩略图、视频预览的转码缓存：也落在测试进程自己的目录里，跟着目录一起清（不设的话应用会放到系统临时目录下，用例跑完留着） */
    Path thumbnailDir() {
        return workDir.resolve("thumbnails");
    }

    /** 管理连接（root）：只在准备库时用，应用和用例都走自己的连接 */
    JdbcTemplate admin() {
        return admin;
    }

    /** 本机 JDBC 地址（管理用）。应用的地址由主配置按 DB_HOST / DB_PORT 自己拼 */
    String adminJdbcUrl() {
        return "jdbc:mysql://" + dbHost() + ":" + dbPort() + "/" + DATABASE
                + "?useSSL=false&allowPublicKeyRetrieval=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai";
    }

    /** 迁移目录里参与重放的版本号（空库模式下才有） */
    Set<String> stagedVersions() {
        return stagedVersions;
    }

    /** 库里 flyway 历史里已成功应用的版本号 */
    Set<String> appliedVersions() {
        return appliedVersions;
    }

    void recordStagedVersions(Set<String> versions) {
        this.stagedVersions = Set.copyOf(versions);
    }

    private MySQLContainer startMysql() {
        MySQLContainer container = new MySQLContainer(DockerImageName.parse(MYSQL_IMAGE));
        container.withNetwork(network)
                .withNetworkAliases(MYSQL_ALIAS)
                .withDatabaseName(DATABASE)
                .withUsername("root")
                .withPassword(rootPassword)
                .withCommand("--character-set-server=utf8mb4", "--collation-server=utf8mb4_general_ci");
        container.start();
        return container;
    }

    private GenericContainer<?> startRedis() {
        GenericContainer<?> container = new GenericContainer<>(DockerImageName.parse(REDIS_IMAGE));
        container.withNetwork(network).withNetworkAliases("it-redis").withExposedPorts(6379);
        container.start();
        return container;
    }

    private void prepareDatabase() {
        switch (mode) {
            case EMPTY -> EmptyDbReplayer.replay(this);
            case PRODCOPY -> throw new UnsupportedOperationException(
                    "生产副本模式还没有接上：需要先把副本装进本机容器（见 scripts/it/pull-prod-copy.sh），这一步要单独说一声再做");
        }
    }

    private void loadAppliedVersions() {
        appliedVersions = admin.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = 1 AND version IS NOT NULL", String.class)
                .stream().collect(Collectors.toUnmodifiableSet());
        Integer failed = admin.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0", Integer.class);
        if (failed == null || failed != 0) {
            throw new IllegalStateException("迁移历史里有 " + failed + " 条失败的记录");
        }
    }

    private void createAppUser() {
        admin.execute((java.sql.Connection con) -> {
            try (PreparedStatement ps = con.prepareStatement(
                    "CREATE USER IF NOT EXISTS '" + APP_USER + "'@'%' IDENTIFIED BY ?")) {
                ps.setString(1, appPassword);
                ps.execute();
            }
            return null;
        });
        admin.execute("GRANT SELECT, INSERT, UPDATE, DELETE ON " + DATABASE + ".* TO '" + APP_USER + "'@'%'");
    }

    private void verifyAppUserCanConnect() {
        try (Connection con = DriverManager.getConnection(adminJdbcUrl(), APP_USER, appPassword);
             Statement st = con.createStatement();
             ResultSet rs = st.executeQuery("SELECT DATABASE(), CURRENT_USER()")) {
            if (!rs.next()) {
                throw new IllegalStateException("应用账号 " + APP_USER + " 连上了库但查不到任何结果");
            }
        } catch (SQLException e) {
            throw new IllegalStateException("应用账号 " + APP_USER + " 连不上库：授权或账号没建对", e);
        }
    }

    private static Path locateMainResources() {
        String configured = System.getProperty("aigicrm.it.main-resources", "src/main/resources");
        Path dir = Path.of(configured).toAbsolutePath().normalize();
        if (!Files.isRegularFile(dir.resolve("application.yml"))) {
            throw new IllegalStateException("找不到主配置目录里的 application.yml：" + dir
                    + "。it 档由 failsafe 传入 aigicrm.it.main-resources；在 IDE 里单独跑时把工作目录设成 aigicrm-backend");
        }
        return dir;
    }

    private Path createWorkDir() {
        try {
            Path dir = Files.createTempDirectory("aigicrm-it-");
            Files.createDirectories(dir.resolve("uploads"));
            Files.createDirectories(dir.resolve("exports"));
            Files.createDirectories(dir.resolve("thumbnails"));
            Runtime.getRuntime().addShutdownHook(new Thread(() -> deleteRecursively(dir), "aigicrm-it-cleanup"));
            return dir;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static void deleteRecursively(Path root) {
        try (Stream<Path> walk = Files.walk(root)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // 进程正在退出，删不掉的临时文件交给系统清理
                }
            });
        } catch (IOException ignored) {
            // 目录已经不在了
        }
    }

    private void close() {
        // 尽力收掉已经起来的东西；收不掉的由 Testcontainers 的回收容器在进程退出后处理
        try {
            if (redis != null) {
                redis.stop();
            }
        } catch (RuntimeException ignored) {
            // 收尾失败不盖住原始的失败原因
        }
        try {
            if (mysql != null) {
                mysql.stop();
            }
        } catch (RuntimeException ignored) {
            // 同上
        }
        try {
            if (network != null) {
                network.close();
            }
        } catch (RuntimeException ignored) {
            // 同上
        }
    }

    /** 取数方式 */
    enum Mode {
        EMPTY, PRODCOPY;

        static Mode fromEnv() {
            String raw = System.getenv("AIGI_IT_MODE");
            String value = raw == null || raw.isBlank() ? "empty" : raw.trim();
            return switch (value) {
                case "empty" -> EMPTY;
                case "prodcopy" -> PRODCOPY;
                default -> throw new IllegalArgumentException(
                        "AIGI_IT_MODE 只认 empty 或 prodcopy，当前是「" + raw + "」");
            };
        }
    }
}
