package com.aigicrm.common.scope;

import com.aigicrm.module.auth.service.AuthService;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysPositionMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.spring.MybatisSqlSessionFactoryBean;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.SqlSessionTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Set;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * 【FILTER-OPTIONS-DELTA-20261207】集团成员口径 GroupScopeUtil.userIdsInGroup 的真跑用例（H2 MySQL 模式）。
 *
 * <p>此前没有任何测试断言这段 SQL 的执行结果。生产上「绑了岗位但岗位没有组织」的人两个分支都落空，
 * 被算成不属于任何集团——能登录却从所有选人下拉里消失。</p>
 *
 * <p>口径 = 登录规则 AuthService.resolveGroupIds：启用的岗位能推出集团（岗位组织记录存在且带集团）就用岗位的；
 * 一个都推不出，才回退本人组织。两处在同一份数据上逐人对账，再分叉即红。</p>
 *
 * <p>夹具（集团 1 = 主集团，集团 2 = 另一集团）：部门 10/11/12 属集团 1，20 属集团 2，30 不属于任何集团，
 * 40 属集团 1 但已停用，99 不存在。</p>
 */
class GroupScopeUtilUserIdsInGroupTest {

    private static final long GROUP_MAIN = 1L;
    private static final long GROUP_OTHER = 2L;

    private static JdbcTemplate jdbc;
    private static AuthService authService;

    @BeforeAll
    static void seed() throws Exception {
        org.h2.jdbcx.JdbcDataSource ds = new org.h2.jdbcx.JdbcDataSource();
        ds.setURL("jdbc:h2:mem:groupmembership;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE sys_dept (id BIGINT PRIMARY KEY, parent_id BIGINT, group_id BIGINT, legal_entity_id BIGINT, "
                + "dept_name VARCHAR(50), dept_code VARCHAR(50), dept_type INT, leader_id BIGINT, sort_order INT, status INT, "
                + "created_at TIMESTAMP, updated_at TIMESTAMP)");
        jdbc.execute("CREATE TABLE sys_user (id BIGINT PRIMARY KEY, username VARCHAR(50), password VARCHAR(100), real_name VARCHAR(50), "
                + "phone VARCHAR(20), email VARCHAR(50), wechat_openid VARCHAR(50), wechat_unionid VARCHAR(50), avatar VARCHAR(200), "
                + "dept_id BIGINT, office_id BIGINT, org_id BIGINT, manager_id BIGINT, data_scope_override VARCHAR(30), "
                + "leave_status VARCHAR(20), leave_date DATE, leave_reason VARCHAR(200), pwd_changed_at TIMESTAMP, "
                + "perm_version INT, pwd_reset_required INT, storage_quota BIGINT, storage_used BIGINT, status INT, "
                // 账号类型（PERSON-PICKER-DELTA-20261208 给实体加的字段）：这里的表结构是手写的，实体加一列就要跟着补，
                // 否则登录规则里 selectById 查整行时报「列不存在」
                + "created_at TIMESTAMP, updated_at TIMESTAMP, deleted INT, account_kind VARCHAR(16) DEFAULT 'normal')");
        jdbc.execute("CREATE TABLE sys_position (id BIGINT PRIMARY KEY, name VARCHAR(50), code VARCHAR(50), description VARCHAR(200), "
                + "org_id BIGINT, group_id BIGINT, status INT, sort INT, create_time TIMESTAMP, update_time TIMESTAMP)");
        jdbc.execute("CREATE TABLE sys_user_position (user_id BIGINT, position_id BIGINT)");

        dept(10L, GROUP_MAIN, 1);
        dept(11L, GROUP_MAIN, 1);
        dept(12L, GROUP_MAIN, 1);
        dept(20L, GROUP_OTHER, 1);
        dept(30L, null, 1);
        dept(40L, GROUP_MAIN, 0);

        position(1L, 11L, 1);    // 有组织（集团 1）
        position(2L, null, 1);   // 没有组织
        position(3L, 12L, 0);    // 有组织但已停用
        position(4L, 30L, 1);    // 组织不属于任何集团
        position(5L, 99L, 1);    // 组织记录不存在
        position(6L, 20L, 1);    // 组织在别的集团
        position(7L, 40L, 1);    // 组织已停用（登录规则不看部门状态）
        position(8L, null, 0);   // 已停用且没有组织

        user(1L, 11L);
        user(2L, 20L);
        user(3L, 20L);   bind(3L, 1L);
        user(4L, 11L);   bind(4L, 2L);
        user(5L, 20L);   bind(5L, 3L);
        user(6L, 11L);   bind(6L, 4L);
        user(7L, 11L);   bind(7L, 5L);
        user(8L, 20L);   bind(8L, 2L); bind(8L, 1L);
        user(9L, 11L);   bind(9L, 6L);
        user(10L, 11L);  bind(10L, 4L); bind(10L, 6L);
        user(11L, null); bind(11L, 2L);
        user(12L, null);
        user(13L, 20L);  bind(13L, 7L);
        user(14L, 11L);  bind(14L, 8L);

        MybatisSqlSessionFactoryBean fb = new MybatisSqlSessionFactoryBean();
        fb.setDataSource(ds);
        MybatisConfiguration cfg = new MybatisConfiguration();
        cfg.setMapUnderscoreToCamelCase(true);
        fb.setConfiguration(cfg);
        cfg.addMapper(SysUserMapper.class);
        cfg.addMapper(SysDeptMapper.class);
        cfg.addMapper(SysPositionMapper.class);
        SqlSessionTemplate template = new SqlSessionTemplate(fb.getObject());
        SysUserMapper userMapper = template.getMapper(SysUserMapper.class);
        SysDeptMapper deptMapper = template.getMapper(SysDeptMapper.class);
        SysPositionMapper positionMapper = template.getMapper(SysPositionMapper.class);

        // 构造方式照 AuthServiceUserInfoScopeTest；岗位/部门/人员三个 mapper 用真实现，登录规则跑的是真实查询
        authService = new AuthService(
                userMapper,
                mock(com.aigicrm.module.system.mapper.SysRoleMapper.class),
                mock(com.aigicrm.module.system.mapper.SysMenuMapper.class),
                deptMapper, positionMapper,
                mock(com.aigicrm.module.system.mapper.SysGroupMapper.class),
                mock(com.aigicrm.security.JwtTokenProvider.class),
                mock(org.springframework.security.crypto.password.PasswordEncoder.class),
                mock(org.springframework.data.redis.core.RedisTemplate.class),
                mock(com.aliyun.dysmsapi20170525.Client.class),
                mock(com.aigicrm.config.SmsConfig.class),
                mock(com.aigicrm.security.SecurityAuditService.class),
                mock(com.aigicrm.common.auth.PermEpochService.class),
                mock(com.aigicrm.module.system.service.RolePermScopeService.class));
    }

    // ---- 夹具 ----

    private static void dept(long id, Long groupId, int status) {
        jdbc.update("INSERT INTO sys_dept (id, parent_id, group_id, status) VALUES (?, 0, ?, ?)", id, groupId, status);
    }

    private static void user(long id, Long orgId) {
        jdbc.update("INSERT INTO sys_user (id, username, real_name, org_id, status, deleted) VALUES (?, ?, ?, ?, 1, 0)",
                id, "t" + id, "成员" + id, orgId);
    }

    private static void position(long id, Long orgId, int status) {
        jdbc.update("INSERT INTO sys_position (id, name, code, org_id, status) VALUES (?, ?, ?, ?, ?)",
                id, "岗位" + id, "pos_" + id, orgId, status);
    }

    private static void bind(long userId, long positionId) {
        jdbc.update("INSERT INTO sys_user_position (user_id, position_id) VALUES (?, ?)", userId, positionId);
    }

    /** 该用户被 userIdsInGroup 算进哪些集团 */
    private static Set<Long> groupsOf(long userId) {
        Set<Long> groups = new TreeSet<>();
        for (long groupId : new long[]{GROUP_MAIN, GROUP_OTHER}) {
            if (GroupScopeUtil.userIdsInGroup(jdbc, groupId).contains(userId)) groups.add(groupId);
        }
        return groups;
    }

    private static Set<Long> members(long groupId) {
        return new TreeSet<>(GroupScopeUtil.userIdsInGroup(jdbc, groupId));
    }

    /** 登录链路的集团归属（AuthService.resolveGroupIds，私有方法经反射调用） */
    @SuppressWarnings("unchecked")
    private static Set<Long> loginGroups(long userId) {
        java.util.List<Long> groups = (java.util.List<Long>) ReflectionTestUtils.invokeMethod(authService, "resolveGroupIds", userId);
        return new TreeSet<>(groups);
    }

    // ---- 规则 ----

    @Test
    void noPosition_fallsBackToOwnOrg() {
        assertEquals(Set.of(GROUP_MAIN), groupsOf(1L));
        assertEquals(Set.of(GROUP_OTHER), groupsOf(2L));
    }

    @Test
    void positionWithOrg_winsOverOwnOrg() {
        // 岗位在集团 1、本人组织在集团 2 → 只算集团 1（与登录一致，不回退）
        assertEquals(Set.of(GROUP_MAIN), groupsOf(3L));
    }

    /** 本次缺陷：此前两个分支都落空，谁也不算 */
    @Test
    void positionWithoutOrg_fallsBackToOwnOrg() {
        assertEquals(Set.of(GROUP_MAIN), groupsOf(4L));
    }

    @Test
    void disabledPosition_doesNotCount() {
        // 登录只认启用岗位（SysPositionMapper.selectByUserId 带 p.status = 1）→ 停用岗位当没有，回退本人组织
        assertEquals(Set.of(GROUP_OTHER), groupsOf(5L));
        assertEquals(Set.of(GROUP_MAIN), groupsOf(14L));
    }

    @Test
    void positionOrgWithoutGroup_fallsBackToOwnOrg() {
        assertEquals(Set.of(GROUP_MAIN), groupsOf(6L));
    }

    @Test
    void positionOrgRowMissing_fallsBackToOwnOrg() {
        assertEquals(Set.of(GROUP_MAIN), groupsOf(7L));
    }

    @Test
    void mixedPositions_anyResolvableOneWins() {
        // 一个岗位没有组织、一个岗位能推出集团 1 → 取集团 1，不回退本人组织（集团 2）
        assertEquals(Set.of(GROUP_MAIN), groupsOf(8L));
        // 一个岗位推不出、一个岗位在集团 2 → 只算集团 2
        assertEquals(Set.of(GROUP_OTHER), groupsOf(10L));
    }

    @Test
    void positionInOtherGroup_notInOwnOrgGroup() {
        assertEquals(Set.of(GROUP_OTHER), groupsOf(9L));
    }

    @Test
    void nothingResolvable_belongsToNoGroup() {
        assertTrue(groupsOf(11L).isEmpty(), "岗位没有组织、本人组织也为空 → 不属于任何集团（与登录一致：无集团归属）");
        assertTrue(groupsOf(12L).isEmpty());
    }

    @Test
    void disabledDeptStillCounts_sameAsLogin() {
        // 登录推导不看部门状态（部门记录在、带集团就算）——集团成员 SQL 与它保持一致
        assertEquals(Set.of(GROUP_MAIN), groupsOf(13L));
    }

    @Test
    void wholeSets() {
        assertEquals(Set.of(1L, 3L, 4L, 6L, 7L, 8L, 13L, 14L), members(GROUP_MAIN));
        assertEquals(Set.of(2L, 5L, 9L, 10L), members(GROUP_OTHER));
        assertTrue(members(3L).isEmpty(), "没有任何部门属于集团 3");
    }

    /** 对账：同一份数据逐人比对，集团成员口径与登录规则不许再分叉 */
    @Test
    void userIdsInGroup_matchesLoginRuleForEveryUser() {
        for (long userId = 1L; userId <= 14L; userId++) {
            assertEquals(loginGroups(userId), groupsOf(userId), "用户 " + userId + " 的集团归属两处不一致");
        }
    }

    @Test
    void nullArgs_returnEmpty() {
        assertTrue(GroupScopeUtil.userIdsInGroup(null, GROUP_MAIN).isEmpty());
        assertTrue(GroupScopeUtil.userIdsInGroup(jdbc, null).isEmpty());
    }
}
