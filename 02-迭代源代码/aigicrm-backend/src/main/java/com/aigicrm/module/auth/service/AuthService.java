package com.aigicrm.module.auth.service;

import com.aliyun.dysmsapi20170525.Client;
import com.aliyun.dysmsapi20170525.models.SendSmsRequest;
import com.aliyun.dysmsapi20170525.models.SendSmsResponse;
import com.aigicrm.common.BusinessException;
import com.aigicrm.config.SmsConfig;
import com.aigicrm.module.auth.dto.*;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.entity.SysGroup;
import com.aigicrm.module.system.entity.SysMenu;
import com.aigicrm.module.system.entity.SysRole;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.*;
import com.aigicrm.security.JwtTokenProvider;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;

import java.util.*;
import java.security.SecureRandom;
import java.time.Duration;


@Slf4j
@Service
@RequiredArgsConstructor
public class AuthService {

    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private static final String RESET_CODE_PREFIX = "pwd_reset:";
    private static final String RESET_RATE_PREFIX = "pwd_reset_rate:";
    private static final String RESET_ERROR_PREFIX = "pwd_reset_error:";
    private static final String LOGIN_FAIL_PREFIX = "login_fail:";
    private static final String LOGIN_FAIL_IP_PREFIX = "login_fail_ip:";
    private static final String LOOKUP_RATE_PREFIX = "pwd_lookup_rate:"; // 忘记密码查询限流（IP）
    private static final long CODE_TTL_SECONDS = 300;
    private static final long RATE_LIMIT_SECONDS = 60;
    private static final int MAX_LOGIN_FAILS = 5;          // 同一IP+用户名最大失败次数
    private static final int MAX_IP_LOGIN_FAILS = 20;      // 同一IP最大失败次数(防跨用户名分布式爆破)

    /** 【安全 2026-08-08】忘记密码查询 IP 限流（60s，防匿名批量枚举用户名）；true=已限流 */
    public boolean lookupRateLimited(String ip) {
        String rateKey = LOOKUP_RATE_PREFIX + ip;
        if (Boolean.TRUE.equals(redisTemplate.hasKey(rateKey))) return true;
        redisTemplate.opsForValue().set(rateKey, 1, Duration.ofSeconds(RATE_LIMIT_SECONDS));
        return false;
    }
    private static final long LOGIN_LOCK_SECONDS = 900;    // 锁定时间 15 分钟
    private static final int MAX_RESET_ERRORS = 5;         // 验证码最大错误次数
    private static final String RESET_IP_PREFIX = "pwd_reset_ip:";
    private static final int MAX_RESET_IP = 10;            // 同一IP窗口内最大发码次数(防短信轰炸/枚举驱动)
    private static final long RESET_IP_LOCK_SECONDS = 3600;

    private final SysUserMapper userMapper;
    private final SysRoleMapper roleMapper;
    private final SysMenuMapper menuMapper;
    private final SysDeptMapper deptMapper;
    private final com.aigicrm.module.system.mapper.SysPositionMapper positionMapper;
    private final com.aigicrm.module.system.mapper.SysGroupMapper groupMapper;
    private final JwtTokenProvider jwtTokenProvider;
    private final PasswordEncoder passwordEncoder;
    private final RedisTemplate<String, Object> redisTemplate;
    private final Client smsClient;
    private final SmsConfig smsConfig;
    private final com.aigicrm.security.SecurityAuditService securityAudit;
    /** 【WP5 2026-11-13】权限版本号(/auth/info 回传双端比对) */
    private final com.aigicrm.common.auth.PermEpochService permEpochService;
    private final com.aigicrm.module.system.service.RolePermScopeService rolePermScopeService;
    /** 【PERM-CENTER-UNIFY-DELTA-20261228】统一引擎读值（非 final：不进 RequiredArgsConstructor 构造器，单测手构不受影响） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private com.aigicrm.common.auth.AuthorizationService authorizationService;
    /** 【2026-12-29】个人级动作授权并入 /auth/info 用（非 final：不进 RequiredArgsConstructor 构造器，单测手构不受影响） */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private org.springframework.jdbc.core.JdbcTemplate jdbcTemplate;

    public LoginResponse login(LoginRequest request, String clientIp) {
        String username = request.getUsername() != null ? request.getUsername().trim() : "";

        // 登录失败次数限流：同一 IP + 用户名
        String failKey = LOGIN_FAIL_PREFIX + clientIp + ":" + username;
        Object failCountObj = redisTemplate.opsForValue().get(failKey);
        int failCount = failCountObj != null ? Integer.parseInt(failCountObj.toString()) : 0;
        if (failCount >= MAX_LOGIN_FAILS) {
            throw new BusinessException(401, "登录失败次数过多，请15分钟后再试");
        }

        // 【安全 2026-08-10】IP 级限流：防跨用户名分布式爆破(同一 IP 换不同账号试密码绕过用户名级计数)
        String ipFailKey = LOGIN_FAIL_IP_PREFIX + clientIp;
        Object ipFailObj = redisTemplate.opsForValue().get(ipFailKey);
        int ipFailCount = ipFailObj != null ? Integer.parseInt(ipFailObj.toString()) : 0;
        if (ipFailCount >= MAX_IP_LOGIN_FAILS) {
            throw new BusinessException(401, "登录尝试过于频繁，请稍后再试");
        }

        SysUser user = userMapper.selectOne(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUsername, username)
        );

        // 统一错误提示（不区分账号不存在/密码错误）
        if (user == null || user.getStatus() == 0
                || !passwordEncoder.matches(request.getPassword(), user.getPassword())) {
            failCount++;
            redisTemplate.opsForValue().set(failKey, failCount, Duration.ofSeconds(LOGIN_LOCK_SECONDS));
            ipFailCount++;
            redisTemplate.opsForValue().set(ipFailKey, ipFailCount, Duration.ofSeconds(LOGIN_LOCK_SECONDS));
            // 【BS-A09】对外中性,内部如实留痕(账号存在性/停用状态仅在审计日志,不进响应);
            // 达阈值告警恰好一次(计数即限流计数,跨界那次触发)
            securityAudit.loginFailed(username, clientIp, user != null, user == null || user.getStatus() != 0,
                    failCount, ipFailCount);
            if (failCount == com.aigicrm.security.SecurityAuditService.LOGIN_FAIL_ALERT) {
                securityAudit.loginFailBurst(username, clientIp);
            }
            if (ipFailCount == com.aigicrm.security.SecurityAuditService.LOGIN_FAIL_IP_ALERT) {
                securityAudit.loginFailIpBurst(clientIp);
            }
            throw new BusinessException(401, "账号或密码错误");
        }

        // 登录成功，清除失败计数
        // 【DeepSeek四审 P1 修复 2026-09-22】只清"当前用户名"维度失败计数; IP 维度不再被成功登录清零
        // (旧逻辑允许攻击者穿插一次已知正确账号登录, 清掉同 IP 对其他账号的爆破计数; IP 计数靠 TTL 自然过期)
        redisTemplate.delete(failKey);
        securityAudit.loginSuccess(user.getId(), user.getUsername(), clientIp);

        // 【批④ 2026-08-10 多集团会话】登录推导用户集团集合(岗位→组织→集团, 与 UserDetailsServiceImpl 同口径),
        // 默认当前集团=最小; 多集团用户后续经 switch-group 切换(重签 token)。
        java.util.List<Long> groupIds = resolveGroupIds(user.getId());
        Long currentGroupId = groupIds.isEmpty() ? null : groupIds.stream().min(Long::compareTo).orElse(null);

        String token = jwtTokenProvider.generateToken(user.getId(), user.getUsername(),
                request.getRememberMe() != null && request.getRememberMe(), currentGroupId);

        LoginResponse response = new LoginResponse();
        response.setToken(token);
        response.setUserId(user.getId());
        response.setUsername(user.getUsername());
        response.setRealName(user.getRealName());
        response.setGroupIds(groupIds);
        response.setCurrentGroupId(currentGroupId);
        // 【2026-10-08】集团名(展示用): 修复小程序/PC"当前集团 1"渲染裸 ID。名称缺失时前端回退"集团 <id>"
        response.getGroupNames().putAll(loadGroupNames(groupIds));
        response.setCurrentGroupName(response.getGroupNames().get(currentGroupId));
        // 【2026-08-14 安全 P0】首登强制改密标记随登录下发(初始/重置口令为随机值)
        response.setPwdResetRequired(user.getPwdResetRequired());
        return response;
    }

    /** 【2026-10-08】集团 id→名称映射(批量一次查询; 名称缺失的脏 id 不进映射, 前端回退显示"集团 <id>") */
    private java.util.Map<Long, String> loadGroupNames(java.util.List<Long> groupIds) {
        java.util.Map<Long, String> names = new java.util.LinkedHashMap<>();
        if (groupIds == null || groupIds.isEmpty()) return names;
        for (SysGroup g : groupMapper.selectByIds(groupIds)) {
            if (g != null && g.getGroupName() != null) names.put(g.getId(), g.getGroupName());
        }
        return names;
    }

    /** 【批④】岗位→组织→集团推导(与 UserDetailsServiceImpl:146-164 同口径; 无岗位回退用户默认组织) */
    private java.util.List<Long> resolveGroupIds(Long userId) {
        java.util.Set<Long> ids = new java.util.HashSet<>();
        var positions = positionMapper.selectByUserId(userId);
        for (var pos : positions) {
            if (pos.getOrgId() != null) {
                var dept = deptMapper.selectById(pos.getOrgId());
                if (dept != null && dept.getGroupId() != null) ids.add(dept.getGroupId());
            }
        }
        if (ids.isEmpty()) {
            var u = userMapper.selectById(userId);
            if (u != null && u.getOrgId() != null) {
                var dept = deptMapper.selectById(u.getOrgId());
                if (dept != null && dept.getGroupId() != null) ids.add(dept.getGroupId());
            }
        }
        return new java.util.ArrayList<>(ids);
    }

    /** 【批④】切换会话集团: 校验归属 → 重签 JWT(旧 token 继续有效至过期, 新 token 立即生效) */
    public LoginResponse switchGroup(String currentToken, Long groupId) {
        Long userId = SecurityUtils.getCurrentUserId();
        java.util.List<Long> groupIds = resolveGroupIds(userId);
        if (groupId == null || !groupIds.contains(groupId)) {
            throw new BusinessException(403, "无权切换到该集团");
        }
        var user = userMapper.selectById(userId);
        securityAudit.groupSwitch(userId, user != null ? user.getUsername() : "",
                jwtTokenProvider.getCurrentGroupIdFromToken(currentToken), groupId);
        // 【2026-11-05 用户选 C"保持登录"】切集团重签保留原 token 的保持登录档(rm 声明),
        // 否则多集团用户切换后从 7d 档回落 24h 档, 掉线窗口回归
        boolean rememberTier = jwtTokenProvider.isRememberMeFromToken(currentToken);
        String token = jwtTokenProvider.generateToken(userId, user != null ? user.getUsername() : "",
                rememberTier, groupId);
        LoginResponse response = new LoginResponse();
        response.setToken(token);
        response.setUserId(userId);
        response.setUsername(user != null ? user.getUsername() : "");
        response.setRealName(user != null ? user.getRealName() : "");
        response.setGroupIds(groupIds);
        response.setCurrentGroupId(groupId);
        response.getGroupNames().putAll(loadGroupNames(groupIds));
        response.setCurrentGroupName(response.getGroupNames().get(groupId));
        return response;
    }

    /** 【安全 2026-08-10 M2】注销：按 jti 拉黑当前 token, 立即失效(即使 token 被窃也无法复用) */
    public void logout(String token) {
        if (token != null && !token.isBlank()) {
            jwtTokenProvider.blacklistToken(token);
        }
    }

    /**
     * 【P4.3 2026-11-27】签发 WebSocket 一次性握手票(scope=ws, 60s, 绑定主 token pjti)。
     * 主 JWT 不进 URL；主 token 注销后 pjti 联检让未过期的票同时失效。
     * 只接受主 token 换票，不接受 download/upload 等流转票二次换票。
     */
    /** 【P4.3】当前权限版本（WS 不可用时的 1s 轮询兜底）。 */
    public long currentPermEpoch() {
        return permEpochService.current();
    }

    public Map<String, Object> issueWsTicket(String token) {
        if (token == null || token.isBlank() || !jwtTokenProvider.validateToken(token)) {
            throw new BusinessException(401, "登录已失效，请重新登录");
        }
        if (jwtTokenProvider.getScopeFromToken(token) != null) {
            throw new BusinessException(401, "流转票不能换取实时权限票");
        }
        Long userId = jwtTokenProvider.getUserIdFromToken(token);
        String parentJti = jwtTokenProvider.getJtiFromToken(token);
        String ticket = jwtTokenProvider.generateTransferToken(userId, parentJti, "ws", "perm", 1);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("ticket", ticket);
        result.put("expiresIn", 60);
        return result;
    }

    public UserInfoResponse getUserInfo() {
        Long userId = SecurityUtils.getCurrentUserId();
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }

        SysUser user = userMapper.selectById(userId);
        List<SysRole> roles = roleMapper.selectRolesByUserId(userId);
        List<SysMenu> menus = new ArrayList<>(menuMapper.selectMenusByUserId(userId));
        Set<String> permissions = new LinkedHashSet<>(menuMapper.selectPermissionsByUserId(userId));
        // 【2026-12-29】个人级动作授权（sys_perm_grant 的 USER 行，权限中心「按用户」勾选）并集并入 /auth/info：
        // permissions 加上个人码 + 菜单树并入该码对应菜单行与上级目录链。
        // 此前个人码只在 SecurityUser.permissions 生效（接口 @PreAuthorize 放行），/auth/info 权限集没有 → 前端按码显隐看不到。
        Set<String> personalCodes = personalGrantCodes(userId);
        if (!personalCodes.isEmpty()) {
            permissions.addAll(personalCodes);
            menus = mergePersonalMenus(menus, personalCodes);
        }

        String deptName = "";
        String officeName = "";
        if (user.getDeptId() != null) {
            SysDept dept = deptMapper.selectById(user.getDeptId());
            if (dept != null) deptName = dept.getDeptName();
        }
        if (user.getOfficeId() != null) {
            SysDept office = deptMapper.selectById(user.getOfficeId());
            if (office != null) officeName = office.getDeptName();
        }

        // 构建菜单树
        List<SysMenu> menuTree = buildMenuTree(dedupeByPath(menus), 0L);

        UserInfoResponse response = new UserInfoResponse();
        response.setUserId(user.getId());
        response.setUsername(user.getUsername());
        response.setRealName(user.getRealName());
        response.setAvatar(user.getAvatar());
        response.setDeptName(deptName);
        response.setOfficeName(officeName);
        response.setRoles(roles.stream().map(SysRole::getRoleCode).toList());
        response.setRoleName(roles.isEmpty() ? "" : roles.get(0).getRoleName());
        // 【修复 登录响应 dataScope 展示错误】此前取 roles.get(0)（数据库返回顺序的第一个角色），
        // 与多角色实际生效的"并集/用户级覆盖"后有效范围不一致，仅影响前端展示文案，不影响后端
        // 鉴权（鉴权已经过 UserDetailsServiceImpl 正确计算）。这里改为直接读取当前登录态已计算
        // 好的有效 dataScope，与实际生效范围保持一致。
        String effectiveDataScope = SecurityUtils.getCurrentDataScope();
        response.setDataScope(effectiveDataScope != null ? effectiveDataScope
                : com.aigicrm.common.scope.ModuleScopeModels.defaultTier());
        response.setPositions(positionMapper.selectByUserId(userId).stream()
                .map(position -> new PositionSummary(
                        position.getId(), position.getName(), position.getCode(),
                        position.getOrgId(), position.getGroupId()))
                .toList());
        response.setGroupIds(SecurityUtils.getCurrentGroupIds());
        response.setCurrentGroupId(SecurityUtils.getCurrentUser().getCurrentGroupId());
        // 【2026-10-08】集团名(展示用), 与 LoginResponse 同口径
        response.setGroupNames(loadGroupNames(response.getGroupIds()));
        response.setCurrentGroupName(response.getGroupNames().get(response.getCurrentGroupId()));
        response.setPermissions(permissions);
        response.setOrgAdmin(SecurityUtils.isOrgAdmin());
        // 【2026-11-15 小程序范围摘要】模块级有效范围，供双端展示"以实际范围为准"
        // （PC 此前只读角色级 dataScope——按码配了"仅本人"时界面仍显示"本大区", PERM-SCOPE-DELTA-20261202 已改读本字段）
        // 【PERM-SCOPE-DELTA-20261202】模块清单与范围模型以 ModuleScopeModels 为单一源; statistics 跟随 customer:view
        // (WP1.5: (statistics,view) 档已退役, 统计按来源动作过滤)
        java.util.Map<String, String> moduleScopes = new java.util.LinkedHashMap<>();
        com.aigicrm.security.SecurityUser currentUser = SecurityUtils.getCurrentUser();
        for (String module : com.aigicrm.common.scope.ModuleScopeModels.moduleModels().keySet()) {
            moduleScopes.put(module, authorizationService != null ? authorizationService.legacyScopeCodeFor(currentUser, module) : rolePermScopeService.effectiveScopeCode(currentUser, module, "view"));
        }
        moduleScopes.put("statistics", moduleScopes.get("customer"));
        response.setModuleScopes(moduleScopes);
        java.util.Map<String, String> moduleScopeLabels = new java.util.LinkedHashMap<>();
        moduleScopes.forEach((m, code) -> {
            // 解析不出范围码时按兜底档位下发, 不给双端留 null(文案与码都不缺)
            String effective = code != null ? code : com.aigicrm.common.scope.ModuleScopeModels.defaultTier();
            moduleScopes.put(m, effective);
            // 展示文案: 走档位的模块=中文档位; 公海/激励/文件=模型短标签(不是档位名)
            moduleScopeLabels.put(m, com.aigicrm.common.scope.ModuleScopeModels.displayLabel(m, "view",
                    com.aigicrm.common.enums.DataScopeType.fromCode(effective).getLabel()));
        });
        response.setModuleScopeLabels(moduleScopeLabels);
        response.setScopeModuleLabels(com.aigicrm.common.scope.ModuleScopeModels.moduleLabels());
        response.setScopeTiers(com.aigicrm.common.scope.ModuleScopeModels.tiers());
        response.setScopeModels(com.aigicrm.common.scope.ModuleScopeModels.asMap());
        response.setScopeModelLabels(com.aigicrm.common.scope.ModuleScopeModels.labels());
        response.setScopeModelShortLabels(com.aigicrm.common.scope.ModuleScopeModels.shortLabels());
        response.setScopeDefault(com.aigicrm.common.scope.ModuleScopeModels.defaultTier());
        response.setFileRelativeLevels(com.aigicrm.common.scope.ModuleScopeModels.fileRelativeLevelOptions());
        response.setMenus(menuTree);
        // 【WP5 2026-11-13】权限版本号(/auth/info 回传; 双端比对变更即拉新用户信息)
        response.setPermEpoch(permEpochService.current());
        return response;
    }

    /**
     * 菜单页面节点按 path 去重。
     *
     * 【需求】生产库存在同 path 的冗余 menu_type=2 行(2026-08-05~12 手工写入, 如 /incentive 双行),
     *         导致侧边栏同页面渲染两次(2026-08-15 审计 H4)。
     * 【方法】仅对"页面节点(menu_type=2)且 path 非空"按 path 保留首个; 目录/按钮节点不参与。
     * 【业务规则】同 path 视为同一页面, 保留排序靠前者; 数据侧清理需另行授权执行。
     * 【参数】menus 该用户角色勾选的全部菜单行(flat)
     * 【返回】去重后的列表(顺序保持)
     * 【注意】只读纯函数, 不落库; 数据侧冗余行仍存在, 本方法只消除渲染层面的重复
     */
    private List<SysMenu> dedupeByPath(List<SysMenu> menus) {
        java.util.Set<String> seen = new java.util.HashSet<>();
        return menus.stream()
                .filter(m -> {
                    if (m.getMenuType() == null || m.getMenuType() != 2 || m.getPath() == null) return true;
                    return seen.add(m.getPath());
                })
                .toList();
    }

    /**
     * 【修复 FEAT-20260804-DYNAMIC-MENU】构建下发给前端渲染侧边栏的菜单树。
     * selectMenusByUserId 返回的是该用户角色在 sys_role_menu 里勾选的全部菜单行，
     * 其中包含 menu_type=3 的按钮权限点（只用于 selectPermissionsByUserId 生成权限字符串，
     * 不应作为可点击的导航节点）以及 visible=0 的隐藏路由（如客户详情页）。
     * 这里过滤掉这两类，只把"目录(1)/菜单(2)"且 visible=1 的节点组成树返回给前端。
     */
    private List<SysMenu> buildMenuTree(List<SysMenu> menus, Long parentId) {
        return menus.stream()
                .filter(m -> Objects.equals(m.getParentId(), parentId))
                .filter(m -> m.getMenuType() != null)
                .filter(m -> m.getMenuType() == 1
                        || (m.getMenuType() == 2 && m.getPath() != null && !m.getPath().isBlank()))
                .filter(m -> m.getVisible() == null || m.getVisible() == 1)
                .peek(m -> m.setChildren(buildMenuTree(menus, m.getId())))
                // 【体检 P1 2026-10-12】零子节点的容器节点(目录/组锚点)不下发: 角色只勾锚点未勾
                // 任何子页时, 锚点以空 children 渲染为可点叶子, 点击落入 catchAll NotFound
                // (五个 *-group 锚点在路由表无对应路由)。真正的叶子菜单(menu_type=2 带 path)不受影响。
                .filter(m -> m.getMenuType() == 2 || (m.getChildren() != null && !m.getChildren().isEmpty()))
                .sorted(Comparator.comparingInt(m -> m.getSortOrder() != null ? m.getSortOrder() : 0))
                .toList();
    }

    /** 【2026-12-29】个人级动作授权码（sys_perm_grant USER 行 effect=ALLOW 未过期）；jdbc 未注入（单测直构）返回空集 */
    private Set<String> personalGrantCodes(Long userId) {
        if (jdbcTemplate == null || userId == null) return Set.of();
        try {
            List<String> codes = jdbcTemplate.queryForList(
                    "SELECT DISTINCT action_code FROM sys_perm_grant "
                            + "WHERE tenant_id = 1 AND subject_type = 'USER' AND subject_id = ? "
                            + "AND effect = 'ALLOW' AND grant_kind = 'ACTION' AND (expire_at IS NULL OR expire_at > NOW())",
                    String.class, String.valueOf(userId));
            return new LinkedHashSet<>(codes);
        } catch (Exception e) {
            log.warn("个人级授权码加载失败 userId={}: {}", userId, e.getMessage());
            return Set.of();
        }
    }

    /** 【2026-12-29】个人级授权码对应的菜单行（含上级目录链）并入角色菜单集，供 /auth/info 菜单树使用 */
    private List<SysMenu> mergePersonalMenus(List<SysMenu> menus, Set<String> personalCodes) {
        try {
            List<SysMenu> extra = menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                    .in(SysMenu::getPermission, personalCodes).eq(SysMenu::getStatus, 1));
            if (extra == null || extra.isEmpty()) return menus;
            List<SysMenu> merged = new ArrayList<>(menus);
            Set<Long> have = new HashSet<>();
            for (SysMenu m : menus) if (m.getId() != null) have.add(m.getId());
            for (SysMenu m : extra) {
                if (m.getId() != null && have.add(m.getId())) merged.add(m);
                Long pid = m.getParentId();
                int guard = 0;
                while (pid != null && pid != 0L && guard++ < 20 && have.add(pid)) {
                    SysMenu p = menuMapper.selectById(pid);
                    if (p == null || p.getStatus() == null || p.getStatus() != 1) break;
                    merged.add(p);
                    pid = p.getParentId();
                }
            }
            return merged;
        } catch (Exception e) {
            log.warn("个人级授权菜单装载失败: {}", e.getMessage());
            return menus;
        }
    }

    // ── 忘记密码 ──

    public ForgotPasswordLookupResponse lookupUser(String username) {
        ForgotPasswordLookupResponse resp = new ForgotPasswordLookupResponse();
        SysUser user;
        try {
            user = findActiveUser(username);
        } catch (BusinessException e) {
            // 【安全 2026-08-08 匿名枚举防护】账号不存在也返回中性响应，不暴露账号是否存在
            // 【B6 2026-09-22】中性化口径: 与"存在但无联系方式"同形(全 false 无掩码), 消除存在性 oracle
            return resp;
        }
        resp.setHasPhone(user.getPhone() != null && !user.getPhone().isBlank());
        resp.setHasEmail(user.getEmail() != null && !user.getEmail().isBlank());
        if (resp.isHasPhone()) {
            resp.setMaskedPhone(maskPhone(user.getPhone()));
        }
        if (resp.isHasEmail()) {
            resp.setMaskedEmail(maskEmail(user.getEmail()));
        }
        return resp;
    }

    public void sendResetCode(ForgotPasswordSendCodeRequest request, String clientIp) {
        // 【BS-A09】匿名链路探测留痕+阈值告警(中性化后枚举攻击唯一可见痕迹)
        securityAudit.anonymousProbe("pwd_send_code", request.getUsername(), clientIp);
        // 【对齐 2026-08-08】DTO 声明支持 email 但后端从未实现邮件发送；明确拒绝而非静默降级
        if ("email".equals(request.getMethod())) {
            throw new BusinessException(400, "邮箱验证暂未开通，请使用手机验证");
        }
        // 【安全 2026-08-10 M4】限流前置(在查用户之前) + IP 级计数每次请求:
        //   防枚举驱动短信轰炸(原来先查用户暴露存在性, 且仅按用户名限流, 换用户名可绕)
        String rateKey = RESET_RATE_PREFIX + request.getUsername() + ":phone";
        if (Boolean.TRUE.equals(redisTemplate.hasKey(rateKey))) {
            throw new BusinessException(429, "操作太频繁，请稍后再试");
        }
        String ipRateKey = RESET_IP_PREFIX + clientIp;
        Object ipRateObj = redisTemplate.opsForValue().get(ipRateKey);
        int ipSendCount = ipRateObj != null ? Integer.parseInt(ipRateObj.toString()) : 0;
        if (ipSendCount >= MAX_RESET_IP) {
            throw new BusinessException(429, "操作太频繁，请稍后再试");
        }
        // 每次请求都计 IP 次数(窗口滑动 1h), 无论用户是否存在——封死枚举/轰炸
        redisTemplate.opsForValue().increment(ipRateKey);
        redisTemplate.expire(ipRateKey, Duration.ofSeconds(RESET_IP_LOCK_SECONDS));

        // 【PR-01 P1-06 2026-09-18 防枚举】匿名链路对外中性返回：用户不存在/禁用/未绑手机
        // 一律表现为"已受理"，内部照常记日志。禁止把差异细节抛给匿名调用方。
        SysUser user;
        try {
            user = findActiveUser(request.getUsername());
        } catch (BusinessException e) {
            log.warn("忘记密码发码: 用户不可用(username={}), 对外中性返回", request.getUsername());
            return;
        }

        if (user.getPhone() == null || user.getPhone().isBlank()) {
            log.warn("忘记密码发码: 账号未绑定手机号(username={}), 对外中性返回", request.getUsername());
            return;
        }

        String code = String.format("%06d", SECURE_RANDOM.nextInt(1_000_000));
        String codeKey = RESET_CODE_PREFIX + request.getUsername();
        redisTemplate.opsForValue().set(codeKey, code, Duration.ofSeconds(CODE_TTL_SECONDS));
        redisTemplate.opsForValue().set(rateKey, "1", Duration.ofSeconds(RATE_LIMIT_SECONDS));

        try {
            SendSmsRequest smsRequest = new SendSmsRequest()
                    .setPhoneNumbers(user.getPhone())
                    .setSignName(smsConfig.getSignName())
                    .setTemplateCode(smsConfig.getTemplateCode())
                    .setTemplateParam("{\"code\":\"" + code + "\"}");
            SendSmsResponse resp = smsClient.sendSms(smsRequest);
            if (!"OK".equals(resp.getBody().getCode())) {
                log.error("短信发送失败: {}, {}", resp.getBody().getCode(), resp.getBody().getMessage());
                throw new BusinessException(500, "短信发送失败: " + resp.getBody().getMessage());
            }
            log.info("【密码重置验证码】短信已发送至 {}，用户: {}", maskPhone(user.getPhone()), request.getUsername());
        } catch (BusinessException e) {
            throw e;
        } catch (Exception e) {
            log.error("短信发送异常", e);
            throw new BusinessException(500, "短信发送失败，请稍后重试");
        }
    }

    public void resetPassword(ForgotPasswordResetRequest request) {
        // 【BS-A09】匿名链路探测留痕(ip 由调用方链路无法稳定取得时记 unknown)
        securityAudit.anonymousProbe("pwd_reset", request.getUsername(), "unknown");
        // 【PR-01 P1-06 2026-09-18 防枚举】用户不存在/禁用一律报"验证码错误或已过期"，
        // 不向匿名调用方区分"用户不存在"与"验证码不对"。
        SysUser user;
        try {
            user = findActiveUser(request.getUsername());
        } catch (BusinessException e) {
            throw new BusinessException(400, "验证码错误或已过期");
        }

        // 验证码错误次数限制
        String errorKey = RESET_ERROR_PREFIX + request.getUsername();
        Object errorCountObj = redisTemplate.opsForValue().get(errorKey);
        int errorCount = errorCountObj != null ? Integer.parseInt(errorCountObj.toString()) : 0;
        if (errorCount >= MAX_RESET_ERRORS) {
            throw new BusinessException(429, "验证码错误次数过多，请15分钟后再试");
        }

        String codeKey = RESET_CODE_PREFIX + request.getUsername();
        Object stored = redisTemplate.opsForValue().get(codeKey);
        // 【GPT复审 P1-08 2026-09-21】三态文案归一: "无验证码/验证码错误/用户不存在"统一为同一句,
        // 消除"该账号存在但未发码"与"账号不存在"的可区分信号(原三种不同文案可辅助枚举)
        if (stored == null || !request.getCode().trim().equals(stored.toString().trim())) {
            if (stored != null) {
                errorCount++;
                redisTemplate.opsForValue().set(errorKey, errorCount, Duration.ofSeconds(LOGIN_LOCK_SECONDS));
            }
            throw new BusinessException(400, "验证码错误或已过期");
        }

        com.aigicrm.common.security.PasswordPolicy.validate(request.getNewPassword());
        user.setPassword(passwordEncoder.encode(request.getNewPassword()));
        // 【2026-08-15 安全审计 H2】忘记密码与 changePassword/管理员重置同口径: 落库 DB 级改密时刻,
        // 使 JwtAuthFilter 的 pwd_changed_at 撤销校验覆盖本路径(此前仅 Redis 撤销, fail-open + TTL 到期后旧 token 复活)。
        // 【AUTH-01 2026-12-30】pwd_changed_at 已升为 DATETIME(3)：截断到毫秒，同秒改密旧 token 也能精确失效
        user.setPwdChangedAt(java.time.LocalDateTime.now().truncatedTo(java.time.temporal.ChronoUnit.MILLIS));
        userMapper.updateById(user);
        // 【修复 2026-08-10 P2-13】忘记密码重置后旧 token 立即失效
        jwtTokenProvider.markPasswordChanged(user.getId());
        redisTemplate.delete(codeKey);
        redisTemplate.delete(errorKey);
    }

    private SysUser findActiveUser(String username) {
        SysUser user = userMapper.selectOne(
                new LambdaQueryWrapper<SysUser>()
                        .eq(SysUser::getUsername, username)
                        .eq(SysUser::getDeleted, 0)
        );
        if (user == null) {
            throw new BusinessException(400, "用户不存在");
        }
        if (user.getStatus() == 0) {
            throw new BusinessException(400, "账号已被禁用");
        }
        return user;
    }

    private String maskPhone(String phone) {
        if (phone.length() < 7) return phone;
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }

    private String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 1) return email;
        return email.charAt(0) + "***" + email.substring(at);
    }
}
