package com.aigicrm.it;

import com.jayway.jsonpath.JsonPath;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.core.env.Environment;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 【QUALITY-BASE-DELTA-20261208 S2】真库集成测试的基座：应用整个启动起来，连 {@link ItEnvironment} 起的真库和 Redis。
 *
 * <p>所有 {@code *IT} 继承这一个类、共用同一个应用上下文。要点：</p>
 * <ul>
 *   <li><b>测的是主配置。</b> 测试目录里有一份只含租户开关的 {@code application.yml}，它在类路径上排在前面，
 *       会把主配置整个遮住（现有单元测试都只起最小上下文，正好不要主配置）。集成测试相反，要的就是主配置，
 *       所以用 {@code spring.config.location} 显式指回 {@code src/main/resources/}，不另抄一份。</li>
 *   <li><b>按生产档启动。</b> {@code prod} 档把租户隔离钉成开、接口文档关、幂等严格；启动自检会逐张表查
 *       {@code tenant_id} 列。CI 的启动冒烟不带 prod 档，这一段此前没有任何自动检查覆盖。</li>
 *   <li><b>连接参数走生产的名字。</b> 主配置里是 {@code DB_HOST} / {@code DB_PORT} / {@code DB_NAME} / {@code DB_USER} /
 *       {@code DB_PASSWORD} / {@code REDIS_HOST} / {@code REDIS_PORT} / {@code JWT_SECRET} 这些占位符，部署脚本用环境变量喂，
 *       这里用同样的名字喂容器的地址——数据源地址（含排序规则、时区这些连接参数）仍然只有主配置里那一份。</li>
 *   <li>这些动态属性的优先级高于环境变量：本机 shell 里碰巧有同名的变量，也不会被带进测试。</li>
 * </ul>
 *
 * <p>只由 failsafe 在 {@code it} 档里运行（{@code mvn verify -Pit}）；默认构建不跑它们，也不需要 Docker。</p>
 */
@SpringBootTest(properties = {
        // 迁移脚本也从这个目录读（见 EmptyDbReplayer）；failsafe 传入绝对路径，IDE 里默认相对模块目录
        "spring.config.location=file:${aigicrm.it.main-resources:./src/main/resources}/",
        // @ActiveProfiles 只设置激活的档；MybatisPlusConfig 判断「是不是生产」读的是这个属性，
        // 生产部署时它来自环境变量 SPRING_PROFILES_ACTIVE
        "spring.profiles.active=prod"
})
@AutoConfigureMockMvc
@ActiveProfiles("prod")
abstract class AbstractRealDbIT {

    /** 只在测试进程里用的签名密钥，不是任何环境的真实密钥 */
    private static final String IT_JWT_SECRET = "aigicrm-integration-test-only-signing-key-not-a-real-secret";

    /** 真库环境：第一次访问时把容器起好、把库备好；起不来这里就会失败，后面继承的用例全部失败而不是跳过 */
    static final ItEnvironment ENV = ItEnvironment.get();

    /** 应用上下文 */
    @Autowired
    protected ApplicationContext applicationContext;

    /** 应用的运行环境（属性与激活的档） */
    @Autowired
    protected Environment environment;

    /** 应用的连接：账号与生产同名，只有增删改查权限 */
    @Autowired
    protected JdbcTemplate appJdbc;

    /** 走完整的安全过滤链，不发真实网络请求 */
    @Autowired
    protected MockMvc mockMvc;

    @DynamicPropertySource
    static void realDatabase(DynamicPropertyRegistry registry) {
        registry.add("DB_HOST", ENV::dbHost);
        registry.add("DB_PORT", () -> String.valueOf(ENV.dbPort()));
        registry.add("DB_NAME", ENV::dbName);
        registry.add("DB_USER", ENV::dbUser);
        registry.add("DB_PASSWORD", ENV::dbPassword);
        registry.add("REDIS_HOST", ENV::redisHost);
        registry.add("REDIS_PORT", () -> String.valueOf(ENV.redisPort()));
        registry.add("JWT_SECRET", () -> IT_JWT_SECRET);
        // 不给本机环境变量留改写这些开关的余地：租户隔离与生产一致开着；文件落在本机临时目录
        registry.add("aigicrm.tenant.enable", () -> "true");
        registry.add("file.storage-type", () -> "local");
        registry.add("file.upload-dir", () -> ENV.uploadDir().toString());
        registry.add("file.export-dir", () -> ENV.exportDir().toString());
        // 缩略图、视频预览的转码缓存也落在测试进程自己的目录里（不设的话应用会放到系统临时目录下，用例跑完留着）
        registry.add("file.thumbnail-cache-dir", () -> ENV.thumbnailDir().toString());
    }

    /** 新建一份夹具：每个测试类自己一份，用完调 cleanup()。口令经应用自己的加密器散列，登录时走真实的比对 */
    protected ItFixtures newFixtures() {
        return new ItFixtures(appJdbc, applicationContext.getBean(PasswordEncoder.class));
    }

    /** 真登录（POST /api/auth/login）：走限流、口令比对、集团推导和签发令牌的全过程，返回整个响应正文 */
    protected String loginResponse(ItFixtures fixtures, String username) throws Exception {
        String body = JsonPath.parse(java.util.Map.of("username", username, "password", fixtures.password())).jsonString();
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** 真登录后拿到令牌 */
    protected String login(ItFixtures fixtures, String username) throws Exception {
        return JsonPath.read(loginResponse(fixtures, username), "$.data.token");
    }

    /** 带令牌调一个接口，要求业务码成功，返回响应正文 */
    protected String getJson(String token, String path) throws Exception {
        MvcResult result = mockMvc.perform(get(path).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** 带令牌、带查询参数调一个接口，要求业务码成功，返回响应正文。
     *  参数放的是解码以后的值——模拟请求不会替我们解码拼在地址里的转义 */
    protected String getJson(String token, String path, MultiValueMap<String, String> params) throws Exception {
        MvcResult result = mockMvc.perform(get(path).params(params).header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** 一组查询参数：键与值交替着写 */
    protected static MultiValueMap<String, String> params(String... pairs) {
        MultiValueMap<String, String> params = new LinkedMultiValueMap<>();
        for (int i = 0; i < pairs.length; i += 2) {
            params.add(pairs[i], pairs[i + 1]);
        }
        return params;
    }

    /** 响应里某个路径下的数值集合（编号都是整数） */
    protected static Set<Long> longSet(String json, String path) {
        Set<Long> out = new TreeSet<>();
        for (Object value : JsonPath.<List<Object>>read(json, path)) {
            out.add(((Number) value).longValue());
        }
        return out;
    }

    /** 当前登录人在客户列表里能看到的客户编号（翻页取全） */
    protected Set<Long> visibleCustomerIds(String token) throws Exception {
        Set<Long> ids = new TreeSet<>();
        int current = 1;
        while (true) {
            String json = getJson(token, "/api/customer/list?current=" + current + "&size=500");
            ids.addAll(longSet(json, "$.data.records[*].id"));
            long total = ((Number) JsonPath.read(json, "$.data.total")).longValue();
            if ((long) current * 500 >= total) {
                return ids;
            }
            current++;
        }
    }
}
