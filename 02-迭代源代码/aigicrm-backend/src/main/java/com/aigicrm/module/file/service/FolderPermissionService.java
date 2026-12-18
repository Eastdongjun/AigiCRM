package com.aigicrm.module.file.service;

import com.aigicrm.common.scope.OrgScopeResolver;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.entity.BizFileFolder;
import com.aigicrm.module.file.entity.BizFolderTypeDefault;
import com.aigicrm.module.file.mapper.BizFileFolderMapper;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.file.mapper.BizFolderTypeDefaultMapper;
import com.aigicrm.module.system.entity.SysDept;
import com.aigicrm.module.system.entity.SysRole;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysRoleMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;


/**
 * 【2026-11-10 文件权限终版：组织底座】用户令"开干全部都要做"。
 * 模型一句话: 文件跟着人走, 人跟着组织走, 组织决定看得见什么; 动作跟矩阵走, 例外跟授权走, 授权必须过期。
 *
 * 【DEC-020 2026-12-06 用户裁决 2026-11-27】私人空间(private)只属于本人: 别人的私人夹/私人文件对任何人
 *   都不可见不可管——admin、上级链、组织档位、权限中心配的授权(旧表与统一授权引擎)在 private 上一律不参与;
 *   唯一通路是上传者本人主动分享(biz_file_share, 见 FileQueryService.canDownloadFile)。本条先于下面两条判定链。
 * 判定链(文件夹): admin > 创建人 > 创建人上级链 > 例外授权(未过期) > 组织矩阵(file,manage)
 * 判定链(文件):   admin > 上传者本人恒可管 > 上传者上级链 > 例外授权(未过期) > 组织矩阵(动作分view/manage/delete)
 *   - 矩阵动作映射: view/download→(file,view); upload/rename/replace/share→(file,manage); delete→(file,delete)
 *   - 逐夹 ACL 已退役(V2026.11.10.1 转换为 folder_id 定向授权, 代码停读 biz_folder_acl)
 *   - 公共"全员可见"兜底已删除(拍板①B: 看也按组织收窄); 跨组织通道=分享/例外授权, 别无暗门
 * 归属快照: biz_file.org_id/biz_file_folder.org_id(上传/建夹时组织节点, 转岗不漂移), 授权 scope_org_id 匹配用。
 */
@Service
@RequiredArgsConstructor
public class FolderPermissionService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_FABUSHI_VIEW = "fabushi:view";
    private static final String LIT_FABUSHI = "fabushi";
    private static final String LIT_FILE_VIEW = "file:view";
    private static final String LIT_FILE_EDIT = "file:edit";
    private static final String LIT_FILE_SHARE = "file:share";
    private static final String LIT_FILE_DELETE = "file:delete";
    private static final String LIT_PRIVATE = "private";


    public static final String P_VIEW = "view";
    public static final String P_UPLOAD = "upload";
    /** 伞词(ACL 转换行遗留): 判定读时展开为 rename∨replace; 新授权写入归一细词 */
    public static final String P_EDIT = "edit";
    public static final String P_DELETE = "delete";
    public static final String P_SHARE = "share";
    public static final String P_DOWNLOAD = "download";
    public static final String P_RENAME = "rename";
    public static final String P_REPLACE = "replace";
    public static final String P_CREATE = "create";
    public static final String OBJ_FOLDER = "FOLDER";
    public static final String OBJ_FILE = "FILE";
    private static final List<String> ALL_PERMS =
            List.of(P_VIEW, P_UPLOAD, P_EDIT, P_DELETE, P_SHARE, P_DOWNLOAD, P_RENAME, P_REPLACE);
    private static final int MAX_HOP = 5;
    /** 矩阵模块名 */
    public static final String MODULE_FILE = "file";

    private final BizFileFolderMapper folderMapper;
    private final BizFileMapper fileMapper;
    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final SysRoleMapper roleMapper;
    private final BizFolderTypeDefaultMapper grantMapper;
    private final OrgScopeResolver scopeResolver;

    /** 【2026-11-17 阶段二】统一授权引擎；单测/旧上下文可缺省（缺省=只走旧链）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    private FileGrantService fileGrantService;

    /** 【R2-FABUSHI-SCOPE-001 2026-11-22】社区型法布施文件识别；单测/旧上下文可缺省（缺省=不启用社区放行）。 */
    private JdbcTemplate jdbc;

    /** 可选依赖用 setter 注入，兼顾单测/旧上下文缺省；避免字段注入（S6813）。 */
    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setJdbc(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    // ==================== 判定入口 ====================

    /**
     * 【admin 权限不再隐式全通】admin 仍然拥有"跨组织数据面"，但**动作码必须真实持有**：
     * 权限中心取消 file:delete 后，admin 不能再借 folder:manage 删夹；取消 file:share 后不能分享。
     * 数据范围（ORB/ORG）仍由 admin 全通口径处理，本方法只收口动作。
     */
    private boolean adminActionAllowed(String action) {
        return switch (action == null ? "" : action) {
            case P_VIEW, P_DOWNLOAD -> SecurityUtils.hasAuthority(LIT_FILE_VIEW);
            case P_UPLOAD -> SecurityUtils.hasAuthority("file:upload");
            case P_RENAME, P_REPLACE, P_EDIT -> SecurityUtils.hasAuthority(LIT_FILE_EDIT);
            case P_SHARE -> SecurityUtils.hasAuthority(LIT_FILE_SHARE);
            case P_DELETE -> SecurityUtils.hasAuthority(LIT_FILE_DELETE);
            case P_CREATE -> SecurityUtils.hasAuthority("file:folder:manage");
            default -> false;
        };
    }

    /** admin 的夹按钮视图：只输出实际持有的 file:* 码，避免"按钮可见、点后 403"。 */
    private List<String> adminFolderPerms() {
        List<String> p = new ArrayList<>();
        if (SecurityUtils.hasAuthority(LIT_FILE_VIEW)) { p.add(P_VIEW); p.add(P_DOWNLOAD); }
        if (SecurityUtils.hasAuthority("file:upload")) p.add(P_UPLOAD);
        if (SecurityUtils.hasAuthority(LIT_FILE_EDIT)) { p.add(P_EDIT); p.add(P_RENAME); p.add(P_REPLACE); }
        if (SecurityUtils.hasAuthority(LIT_FILE_SHARE)) p.add(P_SHARE);
        if (SecurityUtils.hasAuthority(LIT_FILE_DELETE)) p.add(P_DELETE);
        return p;
    }

    /** admin 的文件行按钮视图：与 FILE_ROW_ACTIONS 同词表，但按实际码过滤。 */
    private List<String> adminFileRowPerms() {
        List<String> p = new ArrayList<>();
        if (SecurityUtils.hasAuthority(LIT_FILE_VIEW)) { p.add(P_VIEW); p.add(P_DOWNLOAD); }
        if (SecurityUtils.hasAuthority(LIT_FILE_EDIT)) { p.add(P_RENAME); p.add(P_REPLACE); }
        if (SecurityUtils.hasAuthority(LIT_FILE_SHARE)) p.add(P_SHARE);
        if (SecurityUtils.hasAuthority(LIT_FILE_DELETE)) p.add(P_DELETE);
        return p;
    }

    /** 法布施空间行级按钮：只读 + 独立删除码，不继承 public/private/incentive 的编辑/分享动作。 */
    private List<String> fabushiRowPerms(BizFile file) {
        List<String> p = new ArrayList<>();
        if (SecurityUtils.hasAuthority(LIT_FABUSHI_VIEW)) { p.add(P_VIEW); p.add(P_DOWNLOAD); }
        if (canDeleteFabushiFile(file, SecurityUtils.getCurrentUserId())) p.add(P_DELETE);
        return p;
    }

    /** 夹上下文的动作归组: 夹内文件动作(upload/view/download/share)→FILE 定向授权; 夹自身动作(rename/delete/create)→FOLDER */
    static String ctxObjectTypeOf(String action) {
        return switch (action == null ? "" : action) {
            case P_UPLOAD, P_VIEW, P_DOWNLOAD, P_SHARE, P_EDIT, P_REPLACE -> OBJ_FILE;
            default -> OBJ_FOLDER;
        };
    }

    /**
     * 【DEC-020 2026-12-06】是否「别人的私人夹」: private 且当前人不是夹主。
     * 私人空间只属于本人——admin、上级链、组织档位、权限中心配的授权都不参与；本判定先于判定链的每一环。
     */
    public boolean isOthersPrivateFolder(BizFileFolder folder, Long userId) {
        return isPrivateFolder(folder) && (userId == null || !Objects.equals(folder.getOwnerId(), userId));
    }

    /** 【DEC-020】是否私人夹(授权配置侧也用它拦「给私人空间配授权」)。 */
    public static boolean isPrivateFolder(BizFileFolder folder) {
        return folder != null && LIT_PRIVATE.equals(folder.getFolderType());
    }

    /**
     * 【DEC-020】是否「别人的私人文件」: private 空间(有夹跟夹、无夹按 fileScope)且当前人既不是上传者、
     * 也不是所在私人夹的夹主(夹主的夹=本人的空间, 含历史上由他人传进来的文件)。
     */
    public boolean isOthersPrivateFile(BizFile file, Long userId) {
        if (file == null) return false;
        BizFileFolder ref = file.getFolderId() != null ? folderMapper.selectById(file.getFolderId()) : null;
        return isOthersPrivateFile(file, userId, ref);
    }

    /** 【DEC-020】是否私人文件: fileScope=private 或所在夹是私人夹(任一成立即按私人处理, fail-closed)。 */
    public static boolean isPrivateFile(BizFile file, BizFileFolder ref) {
        return file != null && (LIT_PRIVATE.equals(file.getFileScope()) || isPrivateFolder(ref));
    }

    /** 同上; 调用方已查过所在夹时复用, 免得每个判定点各查一次。 */
    private static boolean isOthersPrivateFile(BizFile file, Long userId, BizFileFolder ref) {
        if (file == null || userId == null || Objects.equals(file.getUploaderId(), userId)) return false;
        if (isPrivateFolder(ref) && Objects.equals(ref.getOwnerId(), userId)) return false;
        return isPrivateFile(file, ref);
    }

    public boolean check(Long folderId, String action, Long userId) {
        if (folderId == null || userId == null) return false;
        BizFileFolder folder = folderMapper.selectById(folderId);
        if (folder == null) return false;
        // 【DEC-020】别人的私人夹先拒: admin / 上级链 / 授权 / 矩阵都排在这之后
        if (isOthersPrivateFolder(folder, userId)) return false;
        if (SecurityUtils.isAdmin()) return adminActionAllowed(action);
        // 【2026-11-17 阶段二】统一授权 DENY 优先于本人/矩阵；ALLOW 作为例外通道。
        if (fileGrantService != null) {
            FileGrantService.Decision d = fileGrantService.decideFolder(folder, action, userId);
            if (d == FileGrantService.Decision.DENY) return false;
            if (d == FileGrantService.Decision.ALLOW) return true;
        }
        return ownerChainOrMatrixAllows(folder, action, userId);
    }

    /**
     * 夹主 / 上级链 / 旧表授权 / 组织矩阵——四条通道按这个顺序判。
     * 公共夹的查看/下载与其余情形最后落到同一个矩阵判定，中间只多一道「私人夹不走矩阵」的二次防线
     * （DEC-020：非夹主含 admin/上级链/授权已在入口拒绝）；保留分支是为了让四条通道的顺序一眼可读。
     */
    private boolean ownerChainOrMatrixAllows(BizFileFolder folder, String action, Long userId) {
        if (Objects.equals(folder.getOwnerId(), userId)) return true;
        if (isManagerChain(userId, folder.getOwnerId())) return true;
        if (grantGranted(ctxObjectTypeOf(action), folder.getFolderType(), folder.getId(), folder.getOrgId(), folder.getOwnerId(), action, userId)) return true;
        // 【2026-11-14 用户令】公共夹的查看/下载按 data_scope；不再“公共夹全员默认”。
        if ("public".equals(folder.getFolderType()) && isPublicReadAction(action)) {
            return deptVisible(folder.getOrgId(), userId, matrixActionOf(action));
        }
        // 【拍板 A 2026-11-14 → DEC-020 2026-12-06】私人夹不走组织矩阵。非夹主(含 admin/上级链/授权)
        // 已在入口拒绝, 这里只是同一口径的二次防线: 同部门普通同事不得因 dept 档看到他人私人夹。
        if (isPrivateFolder(folder)) return false;
        // 【拍板②】矩阵通道锚定夹归属组织(夹.org ∈ 我的可见部门集), 不再按创建人
        return deptVisible(folder.getOrgId(), userId, matrixActionOf(action));
    }

    /**
     * 【S2447 2026-11-23】短路判定结果。原用 {@code Boolean} 三态（true/false/null 表示"无决定"），
     * Sonar 以 CRITICAL 报「Null is returned but a Boolean is expected」——null 是隐式哨兵，
     * 调用方漏判即 NPE。改成显式枚举，编译期就不会漏掉 UNDECIDED 分支。
     */
    private enum ShortCircuit {
        /** 明确放行 */
        ALLOW,
        /** 明确拒绝 */
        DENY,
        /** 无短路结论，继续走矩阵回退 */
        UNDECIDED
    }

    public boolean checkFile(Long fileId, String action, Long userId) {
        if (fileId == null || userId == null) return false;
        BizFile file = fileMapper.selectById(fileId);
        if (file == null) return false;
        BizFileFolder ref = file.getFolderId() != null ? folderMapper.selectById(file.getFolderId()) : null;
        // 【DEC-020】别人的私人文件先拒: admin / 上级链 / 两套授权 / 矩阵都排在这之后
        if (isOthersPrivateFile(file, userId, ref)) return false;
        if (SecurityUtils.isAdmin()) return adminActionAllowed(action);
        ShortCircuit shortCircuit = shortCircuitAllows(file, ref, action, userId);
        if (shortCircuit != ShortCircuit.UNDECIDED) return shortCircuit == ShortCircuit.ALLOW;
        return fallbackMatrix(file, ref, action, userId);
    }

    /** 授权例外/上传者本人/私人夹主/上级链短路；UNDECIDED 表示继续走矩阵回退。
     *  【DEC-020】走到这里的一定不是「别人的私人文件」(入口已拒), 所以上级链/授权只对非私人对象生效。 */
    private ShortCircuit shortCircuitAllows(BizFile file, BizFileFolder ref, String action, Long userId) {
        // 【2026-11-17 阶段二】统一授权 DENY 优先于“上传者本人恒管”；ALLOW 作为例外通道。
        ShortCircuit grantDecision = applyFileGrantDecision(file, action, userId);
        if (grantDecision != ShortCircuit.UNDECIDED) return grantDecision;
        // 【2026-11-10 用户令"A"】上传者本人恒可管理自己上传的文件(改名/替换/删除/分享/下载), 无论在哪个夹
        if (Objects.equals(file.getUploaderId(), userId)) return ShortCircuit.ALLOW;
        // 【DEC-020】私人夹主对自己夹里的文件=全动作(夹主的夹就是本人的空间, 含历史上由他人传进来的文件)
        if (isPrivateFolder(ref) && userId.equals(ref.getOwnerId())) return ShortCircuit.ALLOW;
        if (isManagerChain(userId, file.getUploaderId())) return ShortCircuit.ALLOW;
        return ShortCircuit.UNDECIDED;
    }

    private boolean fallbackMatrix(BizFile file, BizFileFolder ref, String action, Long userId) {
        FolderRef folderRef = toFolderRef(file, ref);
        if (grantGranted(OBJ_FILE, folderRef.folderType(), file.getFolderId(), file.getOrgId(), file.getUploaderId(), action, userId)) return true;
        // 【2026-11-14 用户令】公共夹文件的查看/下载按 data_scope；不再“公共夹全员默认”。
        // 【FILE-DOWNLOAD-SCOPE-ALIGN-DELTA-20261218 · 第五张】夹里的按夹的归属组织；没放进夹的公共文件（含夹行已不存在的）
        // 和列表、行级按钮同一个锚——上传人（matrixVisible）。原来按 file.orgId（上传人办事处 ?? 部门）判 ORG 档，
        // 上传人办事处 ≠ 部门时列表里有、下载 403（生产只读数到 1 条这种文件）。
        if ("public".equals(folderRef.folderType()) && isPublicReadAction(action)) {
            if (folderRef.ref() != null) {
                return deptVisible(folderRef.ref().getOrgId(), userId, matrixActionOf(action));
            }
            Long uploader = file.getUploaderId();
            return uploader != null && matrixVisible(uploader, userId, matrixActionOf(action));
        }
        // 【拍板 A 2026-11-14 → DEC-020 2026-12-06】私人文件不走组织矩阵。非本人已在入口拒绝,
        // 这里是同一口径的二次防线: 有夹跟夹(夹=private); 无夹跟空间锚(fileScope=private)。
        if (folderRef.ref() != null && LIT_PRIVATE.equals(folderRef.ref().getFolderType())) return false;
        // 【2026-11-10 三层定型】无夹文件按 fileScope 定型(激励附件只吃 incentive 类型授权, 公共/私人授权不再误盖)
        if (folderRef.ref() == null && LIT_PRIVATE.equals(file.getFileScope())) return false;
        // 【拍板②】夹内文件跟夹走(夹.org ∈ 可见部门集); 无夹文件(激励附件/公共无夹)跟上传人(OWNER 锚)
        if (folderRef.ref() != null) return deptVisible(folderRef.ref().getOrgId(), userId, matrixActionOf(action));
        Long uploader = file.getUploaderId();
        return uploader != null && matrixVisible(uploader, userId, matrixActionOf(action));
    }

    private ShortCircuit applyFileGrantDecision(BizFile file, String action, Long userId) {
        if (fileGrantService == null) return ShortCircuit.UNDECIDED;
        FileGrantService.Decision d = fileGrantService.decideFile(file, action, userId);
        if (d == FileGrantService.Decision.DENY) return ShortCircuit.DENY;
        if (d == FileGrantService.Decision.ALLOW) return ShortCircuit.ALLOW;
        return ShortCircuit.UNDECIDED;
    }

    private record FolderRef(BizFileFolder ref, String folderType) {}

    /** 所在夹已由 checkFile 入口查好(DEC-020 的私人判定要用), 这里只做「有夹跟夹、无夹按 fileScope」定型。 */
    private FolderRef toFolderRef(BizFile file, BizFileFolder ref) {
        String folderType = ref != null ? ref.getFolderType() : null;
        // 【安全修复 2026-11-12 根因4】无夹文件(激励附件/无夹上传/夹已删孤儿)以 fileScope 为类型锚:
        // 原 null 锚使 grantHitIn 的 "folderType != null 才校验" 约束被跳过, 公共/私人空间的
        // 类型授权可跨空间命中激励附件——与 :106 "激励附件只吃 incentive 类型授权"口径相悖。
        // 空间锚后类型授权不跨空间(生产实测无夹文件 fileScope 无 NULL: incentive 2553/public 2)。
        if (folderType == null && file.getFileScope() != null) folderType = file.getFileScope();
        return new FolderRef(ref, folderType);
    }

    /**
     * 建夹门槛(公共/私人分列): 私人夹=全员可建(控制器 file:folder:manage 码前置, 个人空间天生自由);
     * 公共夹=admin ∨ 例外授权 FOLDER:create ∨ 组织负责人(拍板④: 负责人可建本组织公共夹, org 快照=所辖最高组织)。
     */
    public boolean canCreateFolder(String folderType, Long userId) {
        if (SecurityUtils.isAdmin()) return adminActionAllowed(P_CREATE);
        if (LIT_PRIVATE.equals(folderType)) return true;
        if (grantGranted(OBJ_FOLDER, folderType, null, null, null, P_CREATE, userId)) return true;
        return userId != null && leaderOrgId(userId) != null;
    }

    /** 用户担任负责人的最高组织节点 id(公共夹 org 快照用; 未任负责人=null) */
    public Long leaderOrgId(Long userId) {        List<SysDept> led = deptMapper.selectList(
                new LambdaQueryWrapper<SysDept>().eq(SysDept::getLeaderId, userId));
        if (led == null || led.isEmpty()) return null;
        // 最高=祖先链最短: 逐节点算深度取最浅
        Long best = null; int bestDepth = Integer.MAX_VALUE;
        for (SysDept d : led) {
            int depth = 0; SysDept cur = d;
            while (cur.getParentId() != null && cur.getParentId() != 0 && depth < 50) {
                SysDept parent = deptMapper.selectById(cur.getParentId());
                if (parent == null) break;
                cur = parent; depth++;
            }
            if (depth < bestDepth) { bestDepth = depth; best = d.getId(); }
        }
        return best;
    }

    // ==================== 组织矩阵(底座) ====================

    /** 动作→矩阵档位: view/download→view; upload/rename/replace/share→manage; delete→delete(拍板③独立) */
    static String matrixActionOf(String action) {
        return switch (action == null ? "" : action) {
            case P_VIEW, P_DOWNLOAD -> "view";
            case P_UPLOAD, P_RENAME, P_REPLACE, P_SHARE, P_EDIT -> "manage";
            case P_DELETE -> P_DELETE;
            default -> "view";
        };
    }

    /**
     * 组织矩阵判定: 目标人(anchor=owner/uploader)是否落在 当前登录人 的可见集内。
     * resolveModuleUsers 走权限矩阵(role_perm_scope file 域) + 角色默认 + 系统开关(负责人子树/上级链),
     * null=全部, 集合恒含本人; SecurityUser 缺席(系统任务/测试上下文)=空集 fail-closed。
     */
    private boolean matrixVisible(Long targetUserId, Long currentUserId, String matrixAction) {
        if (targetUserId == null) return false;
        Set<Long> visible = matrixSet(currentUserId, matrixAction);
        // 【2026-11-10 C区验收修复】matrixSet null=全部(all档), 原写法把 null 当不含 → view=all 恒失效
        return visible == null || visible.contains(targetUserId);
    }

    /** 【拍板②】可见部门集(ORG 锚, null=全部)——夹/文件归属过滤用 */
    Set<Long> matrixDeptSet(Long currentUserId, String matrixAction) {
        com.aigicrm.security.SecurityUser user = SecurityUtils.getCurrentUser();
        if (user == null) return Set.of();
        com.aigicrm.common.scope.ScopeRequest req = com.aigicrm.common.scope.ScopeRequest.builder()
                .user(user).module(MODULE_FILE).action(matrixAction)
                .anchor(com.aigicrm.common.scope.ScopeRequest.AnchorType.ORG).build();
        com.aigicrm.common.scope.ScopeDecision d = scopeResolver.resolveScope(req);
        return d == null || d.getVisibleDeptIds() == null ? null : new HashSet<>(d.getVisibleDeptIds());
    }

    private boolean deptVisible(Long orgId, Long userId, String matrixAction) {
        if (orgId == null) return false;
        Set<Long> depts = matrixDeptSet(userId, matrixAction);
        // 【2026-11-10 C区验收修复】null=全部(all档)放行, 对齐 FileService#255 写法
        return depts == null || depts.contains(orgId);
    }

    /** 公共夹查看/下载是 data_scope 语义；上传/分享/编辑/删除仍走授权/矩阵。 */
    private boolean isPublicReadAction(String action) {
        return P_VIEW.equals(action) || P_DOWNLOAD.equals(action);
    }

    /** 可见用户集(OWNER 锚, null=全部); 无夹文件/激励附件过滤用 */
    Set<Long> matrixSet(Long currentUserId, String matrixAction) {
        com.aigicrm.security.SecurityUser user = SecurityUtils.getCurrentUser();
        if (user == null) return Set.of();
        List<Long> ids = scopeResolver.resolveModuleUsers(user, MODULE_FILE, matrixAction);
        return ids == null ? null : new HashSet<>(ids);
    }

    // ==================== 法布施空间 / 版本回滚：独立组织数据范围 ====================

    /**
     * 【2026-11-17 阶段二】法布施文件可见范围(carrier 锚=上传人)：默认 all（公司级），
     * 管理员可在权限中心按角色/人员配置大区/办事处/部门/self。null=全部。
     */
    public java.util.Optional<Set<Long>> fabushiVisibleUploaderIds(Long userId) {
        if (!SecurityUtils.hasAuthority(LIT_FABUSHI_VIEW)) return java.util.Optional.of(Set.of());
        if (SecurityUtils.isAdmin()) return java.util.Optional.empty();
        com.aigicrm.security.SecurityUser user = SecurityUtils.getCurrentUser();
        if (user == null) return java.util.Optional.of(Set.of());
        List<Long> ids = scopeResolver.resolveModuleUsers(user, LIT_FABUSHI, "file_view");
        return ids == null ? java.util.Optional.empty() : java.util.Optional.of(new HashSet<>(ids));
    }

    /**
     * 法布施单文件可见：功能码 fabushi:view + 上传人 ∈ fabushi|file_view 范围。
     * 【R2-FABUSHI-SCOPE-001 根因修复 2026-11-22】社区型内容（已审核书籍 PDF、已发布心得/诵读/正能量附件、
     * 已发布语音评论音频）是全员内容，持 fabushi:view 即放行——不再受上传人数据范围约束。
     * 否则 USER 级通配（module=*、action=*）会遮蔽角色级 fabushi|file_view=all，新账号出现“书可见、PDF 403”。
     * 授权引擎 DENY 仍优先；普通法布施上传（未挂到已发布内容）继续走上传人范围。
     */
    public boolean canViewFabushiFile(BizFile file, Long userId) {
        if (file == null || !SecurityUtils.hasAuthority(LIT_FABUSHI_VIEW)) return false;
        if (isOthersPrivateFile(file, userId)) return false; // 【DEC-020】私人空间不因社区码放行
        if (SecurityUtils.isAdmin()) return true;
        if (fileGrantService != null) {
            FileGrantService.Decision d = fileGrantService.decideFile(file, P_VIEW, userId);
            if (d == FileGrantService.Decision.DENY) return false;
            if (d == FileGrantService.Decision.ALLOW) return true;
        }
        if (isFabushiCommunityFile(file.getId())) return true;
        return moduleOwnerVisible(file.getUploaderId(), LIT_FABUSHI, "file_view");
    }

    /**
     * 社区型法布施文件（社区内容流，全员可见，不设数据范围）：
     * ① 已审核书籍挂载的 PDF（biz_fabushi_book.status=approved 且未删）；
     * ② 已发布内容（每日诵读/每日随施/再读一本）的附件（biz_fabushi_post.status=published 且未删）；
     * ③ 已发布内容下已发布语音评论的音频；
     * ④ 已发布内容下的复诵音频（biz_fabushi_recitation，D14 2026-11-23）。
     * 动态判定：书籍停用/内容下架/删除后立即回落到上传人数据范围通道。
     * 仅做“是否社区内容”的事实查询，功能码 fabushi:view 已在调用方前置。
     */
    boolean isFabushiCommunityFile(Long fileId) {
        // native-sql-audit[1]: 社区内容事实查询，按 fileId 只判“这个文件是否已被已发布的社区内容引用”，
        // 只返回是否存在，不返回业务行。不加租户过滤是有意为之：这是“文件能不能删”的保护性判断，按“有引用就拦”
        // 取宽口径——多拦只会不删，少拦才可能删掉别人正在用的文件。被查的五张社区表都在租户白名单里
        // (2026-11-25 核实；原注释写的“没有租户列”不准，复诵表的租户列由 V2026.11.23.5 补上)，这里刻意不按租户收窄。
        if (fileId == null || jdbc == null) return false;
        Integer n = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ("
                        + "SELECT 1 FROM biz_fabushi_book b WHERE b.pdf_file_id = ? AND b.status = 'approved' AND b.deleted = 0 "
                        + "UNION ALL "
                        + "SELECT 1 FROM biz_fabushi_post_attachment a "
                        + "JOIN biz_fabushi_post p ON p.id = a.post_id "
                        + "WHERE a.file_id = ? AND p.status = 'published' AND p.deleted = 0 "
                        + "UNION ALL "
                        + "SELECT 1 FROM biz_fabushi_comment c "
                        + "JOIN biz_fabushi_post p2 ON p2.id = c.post_id "
                        + "WHERE c.audio_file_id = ? AND c.status = 'published' AND p2.status = 'published' AND p2.deleted = 0"
                        + " UNION ALL "
                        + "SELECT 1 FROM biz_fabushi_recitation r "
                        + "JOIN biz_fabushi_post p3 ON p3.id = r.post_id "
                        + "WHERE r.audio_file_id = ? AND r.deleted = 0 AND p3.status = 'published' AND p3.deleted = 0"
                        + ") t",
                Integer.class, fileId, fileId, fileId, fileId);
        return n != null && n > 0;
    }

    /**
     * 法布施删除：独立功能码 fabushi:file:delete + 上传人 ∈ fabushi|file_delete 范围。
     * 普通销售员/行政默认无此码；管理员勾选角色/人员后再由数据范围收窄。
     */
    public boolean canDeleteFabushiFile(BizFile file, Long userId) {
        if (file == null || !SecurityUtils.hasAuthority("fabushi:file:delete")) return false;
        if (isOthersPrivateFile(file, userId)) return false; // 【DEC-020】私人空间不因社区删除码放行
        if (SecurityUtils.isAdmin()) return true;
        if (fileGrantService != null) {
            FileGrantService.Decision d = fileGrantService.decideFile(file, P_DELETE, userId);
            if (d == FileGrantService.Decision.DENY) return false;
            if (d == FileGrantService.Decision.ALLOW) return true;
        }
        return moduleOwnerVisible(file.getUploaderId(), LIT_FABUSHI, "file_delete");
    }

    /** 文件版本回滚：独立码 + file|version_rollback 范围；未持新码时保留旧 file:edit(replace) 兼容。 */
    public boolean canRollbackVersion(BizFile file, Long userId) {
        if (file == null) return false;
        if (isOthersPrivateFile(file, userId)) return false; // 【DEC-020】别人的私人文件不可回滚
        if (SecurityUtils.hasAuthority("file:version:rollback")) {
            if (SecurityUtils.isAdmin()) return true;
            if (fileGrantService != null) {
                FileGrantService.Decision d = fileGrantService.decideFile(file, "version_rollback", userId);
                if (d == FileGrantService.Decision.DENY) return false;
                if (d == FileGrantService.Decision.ALLOW) return true;
            }
            if (moduleOwnerVisible(file.getUploaderId(), "file", "version_rollback")) return true;
        }
        return checkFile(file.getId(), P_REPLACE, userId);
    }

    /** 【2026-11-17 P1-1】供 FileService 的快速放行路径前置查 DENY（owner/公开/分享路径也受 DENY 约束）。 */
    public boolean hasFileGrantDeny(BizFile file, String action, Long userId) {
        return fileGrantService != null && file != null
                && fileGrantService.decideFile(file, action, userId) == FileGrantService.Decision.DENY;
    }

    /** 模块级 OWNER 锚单条判定：null=all 放行；SecurityUser 缺席 fail-closed。 */
    private boolean moduleOwnerVisible(Long targetUserId, String module, String action) {
        if (targetUserId == null) return false;
        com.aigicrm.security.SecurityUser user = SecurityUtils.getCurrentUser();
        if (user == null) return false;
        var req = com.aigicrm.common.scope.ScopeRequest.builder()
                .user(user).module(module).action(action)
                .anchor(com.aigicrm.common.scope.ScopeRequest.AnchorType.OWNER)
                .targetOwnerId(targetUserId).build();
        return scopeResolver.canAccess(req);
    }

    // ==================== 例外授权(必须过期) ====================

    /** 授权命中: 主体匹配 ∧ 对象组匹配 ∧ 空间/逐夹定向匹配 ∧ 组织范围匹配 ∧ 词表命中 ∧ 未过期
     *  【治本② 2026-11-11】与批量版(grantHitIn)合一为同一实现: 本方法=每次实时查全表(单点判定);
     *  批量视图传入预载 grants 复用同一匹配逻辑(防 N+1), 两路语义永久一致。 */
    private boolean grantGranted(String objectType, String folderType, Long targetFolderId, Long targetOrgId, Long targetOwnerId, String action, Long userId) {
        return grantHitIn(legacyGrants(), objectType, folderType, targetFolderId, targetOrgId, targetOwnerId, action, userId);
    }

    /**
     * 【A2 §2.8 2026-11-18】旧表 biz_folder_type_default 读取统一入口：
     * mode=new 时不再回落旧表（空集=永不命中）；legacy/dual 照旧全表读。
     * owner/manager 恒管、公共夹 data_scope 等基础规则**不受影响**——
     * mode=new 只切断 biz_folder_type_default 这一条例外授权通道（§2.8「不是无 grant 即拒绝」）。
     * 私人空间自 DEC-020 起只属于本人, 这条通道本来就不参与。
     */
    private List<BizFolderTypeDefault> legacyGrants() {
        if (fileGrantService != null && !fileGrantService.legacyFallback()) return List.of();
        return grantMapper.selectList(new LambdaQueryWrapper<>());
    }
    // 【T2 2026-11-12】原 grantGrantedPublic(根目录页级判定口)随 type-perms 端点退役删除——行级 permsForFiles 取代

    /** 【2026-11-10 用户令"区分数据范围"】授权行范围命中: scope_level 空/all=不限; 其余与新表引擎共用
     *  {@link com.aigicrm.common.scope.FileScopeLevels#covers}（PERM-SCOPE-DELTA-20261206 R1 放开到全部档位后两处合成一处）:
     *  以人为锚的档按上传人/属主; 组织类档→夹内对象按夹.org ∈ 该档部门集、无夹文件按上传人 ∈ 该档人员集; 自定义组织没勾组织不命中 */
    private boolean scopeCovers(BizFolderTypeDefault g, Long targetOrgId, Long targetUploaderId) {
        return com.aigicrm.common.scope.FileScopeLevels.covers(scopeResolver, SecurityUtils.getCurrentUser(), g.getScopeLevel(),
                targetOrgId, targetUploaderId);
    }


    private boolean subjectMatches(BizFolderTypeDefault g, Long userId) {
        if ("USER".equals(g.getSubjectType())) return userId != null && userId.equals(g.getSubjectId());
        SysRole role = roleMapper.selectById(g.getSubjectId());
        if (role == null || role.getRoleCode() == null) return false;
        return SecurityUtils.getCurrentRoleCodes().contains(role.getRoleCode());
    }

    // ==================== 按钮权限视图(双词表输出, 兼容 MP includes('edit')) ====================

    public List<String> permsFor(Long folderId, Long userId) {
        if (folderId == null || userId == null) return List.of();
        BizFileFolder folder = folderMapper.selectById(folderId);
        if (folder == null) return List.of();
        // 【DEC-020】别人的私人夹: 任何人都拿不到动作(admin 也不例外)
        if (isOthersPrivateFolder(folder, userId)) return List.of();
        if (SecurityUtils.isAdmin()) return adminFolderPerms();
        if (Objects.equals(folder.getOwnerId(), userId) || isManagerChain(userId, folder.getOwnerId())) {
            return ALL_PERMS;
        }
        // 【修复 2026-11-11 USER级授权验收发现】单夹视图原逐动作走 check()——check 是"夹上下文"入口,
        // ctxObjectTypeOf 把 delete/rename 归 OBJ_FOLDER → FILE 行授权(矩阵文件列)在单夹视图永不点亮
        // (与 permsForBatch 修前的同款脱节, 造成 PC 单夹口缺 delete/rename 而 MP 树回填口有)。
        // 单夹=批量同源化: 直接委托 permsForBatch, 两端视图永远一致。
        return permsForBatch(List.of(folder), userId).getOrDefault(folderId, List.of());
    }

    /**
     * 【修复 2026-11-12 根因5】夹行动作视图: 输出夹自身动作细词(rename/delete), 与 perms(文件动作词)
     * 分字段防词义混叠——勾了"文件改名"不该点亮夹改名按钮, 反之亦然。
     * 判定与夹端点服务层(FileService.renameFolder/deleteFolder 调 check(P_RENAME/P_DELETE))同源:
     * admin>本人>上级链>FOLDER 行授权(OBJ_FOLDER)>矩阵; 单夹两动作直调 check 保证与判定链永不脱节
     * (夹树量级小, N+1 可接受; 若树规模增长再引入缓存)。
     */
    public Map<Long, List<String>> folderActionsForBatch(Collection<BizFileFolder> folders, Long userId) {
        Map<Long, List<String>> result = new HashMap<>();
        if (folders == null || folders.isEmpty()) return result;
        // 【Batch-4 #1】夹自身动作引擎多动作（legacy 旁路时 Map.of——check 内引擎亦旁路, 口径一致）
        Map<Long, Map<String, FileGrantService.Decision>> engineFolders =
                fileGrantService == null ? Map.of()
                        : fileGrantService.decideFoldersMulti(folders, List.of(P_RENAME, P_DELETE), userId);
        for (BizFileFolder folder : folders) {
            List<String> actions = new ArrayList<>();
            // 【DEC-020】别人的私人夹: 夹行动作为空, 引擎 ALLOW 也不点亮(admin 也不例外)
            if (isOthersPrivateFolder(folder, userId)) {
                result.put(folder.getId(), actions);
                continue;
            }
            if (check(folder.getId(), P_RENAME, userId)) mergePerms(actions, P_RENAME);
            if (check(folder.getId(), P_DELETE, userId)) mergePerms(actions, P_DELETE);
            // 引擎 ALLOW 补亮（engine DENY 时 check 已拒——check 先引擎 DENY 短路）
            Map<String, FileGrantService.Decision> e = engineFolders.getOrDefault(folder.getId(), Map.of());
            if (e.get(P_RENAME) == FileGrantService.Decision.ALLOW) mergePerms(actions, P_RENAME);
            if (e.get(P_DELETE) == FileGrantService.Decision.ALLOW) mergePerms(actions, P_DELETE);
            result.put(folder.getId(), actions);
        }
        return result;
    }

    /** 【T2 2026-11-12】行级文件动作词表(细词, 消费端双词兼容): upload 不在行级(上传是夹/根级动作, 公共根另有管理员门槛) */
    private static final List<String> FILE_ROW_ACTIONS = List.of(P_VIEW, P_DOWNLOAD, P_RENAME, P_REPLACE, P_SHARE, P_DELETE);

    /**
     * 【T2 2026-11-12】文件行级按钮视图: 与 checkFile 判定链同源——admin>本人>上级链>
     * FILE 行授权(有夹=夹锚 type/id/org/owner; 无夹=fileScope 空间锚, 与修4 同口径)>
     * 矩阵(有夹=夹.org ∈ 档位部门集; 无夹=上传人 ∈ 档位人员集)。
     * 批量防 N+1: 授权表一次; 夹一次 selectBatchIds; 矩阵档位集按动作缓存(同 permsForBatch 模式)。
     */
    public Map<Long, List<String>> permsForFiles(Collection<BizFile> files, Long userId) {
        Map<Long, List<String>> result = new HashMap<>();
        if (files == null || files.isEmpty()) return result;
        Map<Long, BizFileFolder> refCache = loadFolderRefs(files);
        List<BizFile> visible = new ArrayList<>();
        // 【DEC-020】别人的私人文件: 行级动作一律为空(admin 也不例外)
        for (BizFile f : files) {
            if (isOthersPrivateFile(f, userId, folderRefOf(f, refCache))) result.put(f.getId(), List.of());
            else visible.add(f);
        }
        if (visible.isEmpty()) return result;
        if (SecurityUtils.isAdmin()) {
            List<String> adminPerms = adminFileRowPerms();
            for (BizFile f : visible) {
                result.put(f.getId(), LIT_FABUSHI.equals(f.getFileScope()) ? fabushiRowPerms(f) : adminPerms);
            }
            return result;
        }
        PermsContext ctx = loadFilePermContext(visible, userId, refCache);
        for (BizFile file : visible) {
            result.put(file.getId(), fileRowPerms(file, userId, ctx));
        }
        return result;
    }

    /** 单文件行级按钮：别人的私人文件空集 / DENY 空集 / 法布施只读 / 本人·私人夹主·上级链全动作 / 其余 per-action 并入。 */
    private List<String> fileRowPerms(BizFile file, Long userId, PermsContext ctx) {
        BizFileFolder ref = folderRefOf(file, ctx.refCache());
        String anchorType = ref != null ? ref.getFolderType() : file.getFileScope(); // 无夹=空间锚(修4 同口径)
        // 【DEC-020】别人的私人文件(列表层已过滤, 这里是防御): 行级动作为空
        if (isOthersPrivateFile(file, userId, ref)) {
            return List.of();
        }
        // 【2026-11-17 阶段二】统一授权 DENY 隐藏行按钮（后端 checkFile 已同步拒绝）。
        if (ctx.grantDecisions().get(file.getId()) == FileGrantService.Decision.DENY) {
            return List.of();
        }
        // 【2026-11-17 阶段二】法布施空间独立收口：只读 + fabushi:file:delete，不继承“本人恒管全动作”。
        if (LIT_FABUSHI.equals(anchorType)) {
            return fabushiRowPerms(file);
        }
        Long uploader = file.getUploaderId();
        if (uploader != null && (uploader.equals(userId)
                || ctx.chainCache().computeIfAbsent(uploader, uid -> isManagerChain(userId, uid)))) {
            return FILE_ROW_ACTIONS; // 本人恒管/上级链=全动作
        }
        // 【DEC-020】私人夹主对自己夹内的文件=全动作(含历史上由他人传进自己私人夹的文件)
        if (ref != null && LIT_PRIVATE.equals(anchorType) && userId.equals(ref.getOwnerId())) {
            return FILE_ROW_ACTIONS;
        }
        List<String> perms = new ArrayList<>();
        Map<String, FileGrantService.Decision> enginePerFile =
                ctx.enginePerms().getOrDefault(file.getId(), Map.of());
        for (String p : FILE_ROW_ACTIONS) {
            if (actionPermitted(file, ref, anchorType, p, userId, ctx, enginePerFile)) mergePerms(perms, p);
        }
        // 【2026-11-17 阶段二】版本回滚独立码+数据范围：行级 replace 仅作“可回滚”视图信号；
        // 替换按钮仍由 file:edit 控制，回滚按钮由前端 file:version:rollback 控制。
        if (!perms.contains(P_REPLACE) && SecurityUtils.hasAuthority("file:version:rollback")
                && canRollbackVersion(file, userId)) {
            mergePerms(perms, P_REPLACE);
        }
        return perms;
    }

    private boolean actionPermitted(BizFile file, BizFileFolder ref, String anchorType, String p, Long userId,
                                    PermsContext ctx, Map<String, FileGrantService.Decision> enginePerFile) {
        // 【Batch-4 #1】引擎 per-action 判定先行：DENY 压按钮（矩阵/旧表命中也不亮——与判定链同序）
        FileGrantService.Decision ed = enginePerFile.get(p);
        if (ed == FileGrantService.Decision.DENY) return false;
        // 矩阵档位集按动作缓存一次(部门集=有夹 org 锚 / 人员集=无夹 uploader 锚, 分键)
        boolean hit = ed == FileGrantService.Decision.ALLOW; // 引擎 ALLOW 直接亮
        if (LIT_PRIVATE.equals(anchorType)) {
            // 【拍板 A 2026-11-14 → DEC-020 2026-12-06】私人文件的行级按钮: 本人/私人夹主已在上方全动作返回,
            // 非本人已在入口返回空集——正常上下文走不到这里, 留作防线: 只认引擎授权行, 部门/用户矩阵不参与。
            return hit || grantHitIn(ctx.grants(), OBJ_FILE, anchorType, ref != null ? ref.getId() : null,
                    ref != null ? ref.getOrgId() : file.getOrgId(), file.getUploaderId(), p, userId);
        }
        if (ref != null) {
            Set<Long> depts = ctx.matrixCache().computeIfAbsent("org:" + matrixActionOf(p),
                    k -> matrixDeptSet(userId, matrixActionOf(p)));
            return hit || grantHitIn(ctx.grants(), OBJ_FILE, anchorType, ref.getId(), ref.getOrgId(), ref.getOwnerId(), p, userId)
                    || depts == null || (ref.getOrgId() != null && depts.contains(ref.getOrgId()));
        }
        Set<Long> users = ctx.matrixCache().computeIfAbsent("user:" + matrixActionOf(p),
                k -> matrixSet(userId, matrixActionOf(p)));
        return hit || grantHitIn(ctx.grants(), OBJ_FILE, anchorType, null, file.getOrgId(), file.getUploaderId(), p, userId)
                || users == null || (file.getUploaderId() != null && users.contains(file.getUploaderId()));
    }

    /** 【A1 批量预载】所在夹一次查齐(DEC-020 的私人判定与行级按钮共用), 避免逐文件 N×查询。 */
    private Map<Long, BizFileFolder> loadFolderRefs(Collection<BizFile> files) {
        Map<Long, BizFileFolder> refCache = new HashMap<>();
        Set<Long> folderIds = new HashSet<>();
        for (BizFile f : files) {
            if (f.getFolderId() != null) folderIds.add(f.getFolderId());
        }
        if (!folderIds.isEmpty()) {
            for (BizFileFolder ref : folderMapper.selectByIds(folderIds)) refCache.put(ref.getId(), ref);
        }
        return refCache;
    }

    private static BizFileFolder folderRefOf(BizFile f, Map<Long, BizFileFolder> refCache) {
        return f.getFolderId() != null ? refCache.get(f.getFolderId()) : null;
    }

    /** 【A1 批量预载】一次查 grants + 引擎多动作, 避免逐文件 N×查询；所在夹由调用方预载传入。 */
    private PermsContext loadFilePermContext(Collection<BizFile> files, Long userId, Map<Long, BizFileFolder> refCache) {
        List<BizFolderTypeDefault> grants = legacyGrants();
        // 【Batch-4 #1 按钮视图收口】引擎多动作批量并入：任一模式（legacy 除外）下,
        // 引擎 ALLOW 的动作亮按钮、引擎 DENY 的动作压按钮——与 checkFile 判定 parity。
        Map<Long, FileGrantService.Decision> grantDecisions = fileGrantService == null
                ? Map.of() : fileGrantService.decideFiles(files, P_VIEW, userId);
        Map<Long, Map<String, FileGrantService.Decision>> enginePerms = fileGrantService == null
                ? Map.of() : fileGrantService.decideFilesMulti(files, FILE_ROW_ACTIONS, userId);
        return new PermsContext(grants, refCache, new HashMap<>(), new HashMap<>(), grantDecisions, enginePerms);
    }

    private record PermsContext(List<BizFolderTypeDefault> grants, Map<Long, BizFileFolder> refCache,
                                Map<String, Set<Long>> matrixCache, Map<Long, Boolean> chainCache,
                                Map<Long, FileGrantService.Decision> grantDecisions,
                                Map<Long, Map<String, FileGrantService.Decision>> enginePerms) {}

    /** 批量: 组织集按矩阵动作缓存一次, 授权全表缓存一次, 防逐夹 N+1 */
    public Map<Long, List<String>> permsForBatch(Collection<BizFileFolder> folders, Long userId) {
        Map<Long, List<String>> result = new HashMap<>();
        if (folders == null || folders.isEmpty()) return result;
        // 【DEC-020】别人的私人夹: 动作为空(admin 也不例外)
        List<BizFileFolder> visible = new ArrayList<>();
        for (BizFileFolder f : folders) {
            if (isOthersPrivateFolder(f, userId)) result.put(f.getId(), List.of());
            else visible.add(f);
        }
        if (visible.isEmpty()) return result;
        if (SecurityUtils.isAdmin()) {
            List<String> adminPerms = adminFolderPerms();
            for (BizFileFolder f : visible) result.put(f.getId(), adminPerms);
            return result;
        }
        Map<String, Set<Long>> matrixCache = new HashMap<>();
        List<BizFolderTypeDefault> grants = legacyGrants();
        Map<Long, Boolean> chainCache = new HashMap<>();
        // 【Batch-4 #1】引擎多动作批量（替代逐夹 decideFolder——同时供 DENY 隐藏与 per-action 并入）
        Map<Long, Map<String, FileGrantService.Decision>> engineFolders =
                fileGrantService == null ? Map.of()
                        : fileGrantService.decideFoldersMulti(folders,
                                List.of(P_VIEW, P_UPLOAD, P_DOWNLOAD, P_RENAME, P_REPLACE, P_SHARE, P_DELETE), userId);
        for (BizFileFolder folder : visible) {
            Map<String, FileGrantService.Decision> enginePerFolder =
                    engineFolders.getOrDefault(folder.getId(), Map.of());
            result.put(folder.getId(), folderRowPerms(folder, userId, grants, matrixCache, chainCache, enginePerFolder));
        }
        return result;
    }

    private List<String> folderRowPerms(BizFileFolder folder, Long userId, List<BizFolderTypeDefault> grants,
                                        Map<String, Set<Long>> matrixCache, Map<Long, Boolean> chainCache,
                                        Map<String, FileGrantService.Decision> enginePerFolder) {
        if (enginePerFolder.get(P_VIEW) == FileGrantService.Decision.DENY) {
            return List.of();
        }
        boolean privileged = chainCache.computeIfAbsent(folder.getOwnerId() == null ? -1L : folder.getOwnerId(),
                oid -> oid.equals(userId) || (oid > 0 && isManagerChain(userId, oid)));
        if (privileged) return ALL_PERMS;
        List<String> perms = new ArrayList<>();
        // 【修复 2026-11-11 USER级授权验收发现】此视图循环的 7 个动作全部是"文件动作"(矩阵文件列
        // 勾选存 FILE 行), 但 ctxObjectTypeOf 把 delete/rename 归到 OBJ_FOLDER → 按钮视图查 FOLDER 行
        // 永不命中: 矩阵勾了"删除/改名"、checkFile 实际放行, 双端按钮却不出现(视图与判定脱节)。
        // 该循环对授权行一律按 OBJ_FILE 匹配; ctxObjectTypeOf 保留给夹自身动作入口(check 的夹上下文)。
        for (String p : List.of(P_VIEW, P_UPLOAD, P_DOWNLOAD, P_RENAME, P_REPLACE, P_SHARE, P_DELETE)) {
            if (folderActionPermitted(folder, p, userId, grants, matrixCache, enginePerFolder)) {
                mergePerms(perms, p);
            }
        }
        return perms;
    }

    private boolean folderActionPermitted(BizFileFolder folder, String p, Long userId,
                                          List<BizFolderTypeDefault> grants, Map<String, Set<Long>> matrixCache,
                                          Map<String, FileGrantService.Decision> enginePerFolder) {
        FileGrantService.Decision ed = enginePerFolder.get(p);
        if (ed == FileGrantService.Decision.DENY) return false; // per-action DENY 压按钮(与判定链同序)
        if (ed == FileGrantService.Decision.ALLOW) return true; // 引擎命中直接亮
        // 【拍板 A 2026-11-14】私人夹按钮视图跳过部门矩阵(仅授权行)——同部门同事不得亮他人私人夹按钮;
        // 树可见性(visibleFolderIds 经 permsFor)随之收口, 树/列表/按钮三方同口径。
        Set<Long> depts = LIT_PRIVATE.equals(folder.getFolderType())
                ? Set.of() : matrixCache.computeIfAbsent(matrixActionOf(p), ma -> matrixDeptSet(userId, ma));
        // 【2026-11-10 C区验收修复】null=全部(all档)放行, 对齐 FileService#255; 原写法致全员可看档在批量夹判定恒失效
        return depts == null || (folder.getOrgId() != null && depts.contains(folder.getOrgId()))
                || grantHitIn(grants, OBJ_FILE, folder.getFolderType(), folder.getId(), folder.getOrgId(),
                        folder.getOwnerId(), p, userId);
    }

    private boolean grantHitIn(List<BizFolderTypeDefault> grants, String objectType, String folderType, Long targetFolderId, Long targetOrgId, Long targetOwnerId, String action, Long userId) {
        LocalDateTime now = LocalDateTime.now();
        for (BizFolderTypeDefault g : grants) {
            if (!grantTargetMatches(g, objectType, folderType, targetFolderId, targetOrgId)) continue;
            if (grantSubjectMatches(g, targetOrgId, targetOwnerId, action, userId, now)) return true;
        }
        return false;
    }

    /** 授权行与目标对象/组织是否匹配（S3776 拆分，语义与原内联校验一致）。 */
    private boolean grantTargetMatches(BizFolderTypeDefault g, String objectType, String folderType,
                                       Long targetFolderId, Long targetOrgId) {
        if (!Objects.equals(g.getObjectType(), objectType)) return false;
        if (g.getFolderId() != null && !g.getFolderId().equals(targetFolderId)) return false;
        if (g.getFolderId() == null && folderType != null && !Objects.equals(g.getFolderType(), folderType)) return false;
        return g.getScopeOrgId() == null || g.getScopeOrgId().equals(targetOrgId);
    }

    /** 授权行与当前用户/动作是否匹配（S3776 拆分，语义与原内联校验一致）。 */
    private boolean grantSubjectMatches(BizFolderTypeDefault g, Long targetOrgId, Long targetOwnerId,
                                        String action, Long userId, LocalDateTime now) {
        if (g.getExpiresAt() != null && g.getExpiresAt().isBefore(now)) return false;
        if (!subjectMatches(g, userId)) return false;
        // 【治本② 2026-11-11】补 scopeCovers(与单点判定 grantGranted 对齐): 原批量版漏范围命中
        // 检查, 带 scope_level 档位的授权行在按钮视图绕过范围(与实际 checkFile 判定不一致)。
        if (!scopeCovers(g, targetOrgId, targetOwnerId)) return false;
        return csvHas(g.getPerms(), action);
    }

    /** 【①B 列表过滤】该夹是否存在命中当前人的 FILE view 定向授权(=夹内全部文件对其可见) */
    public boolean grantCoversFolderFiles(String folderType, Long folderId, Long orgId, Long userId) {
        return grantGranted(OBJ_FILE, folderType, folderId, orgId, null, P_VIEW, userId);
    }

    // ==================== 上级链(个人以下) ====================

    public boolean isManagerChain(Long upperId, Long lowerId) {
        if (upperId == null || lowerId == null) return false;
        SysUser lower = userMapper.selectById(lowerId);
        if (lower == null) return false;
        if (managerChainHit(upperId, lower)) return true;
        return deptLeaderChainHit(upperId, lower);
    }

    private boolean managerChainHit(Long upperId, SysUser lower) {
        SysUser cur = lower;
        for (int i = 0; i < MAX_HOP && cur != null; i++) {
            if (cur.getManagerId() != null) {
                if (cur.getManagerId().equals(upperId)) return true;
                cur = userMapper.selectById(cur.getManagerId());
            } else break;
        }
        return false;
    }

    private boolean deptLeaderChainHit(Long upperId, SysUser lower) {
        if (lower.getManagerId() != null || lower.getDeptId() == null) return false;
        SysDept dept = deptMapper.selectById(lower.getDeptId());
        for (int i = 0; i < MAX_HOP && dept != null; i++) {
            if (dept.getLeaderId() != null && dept.getLeaderId().equals(upperId)) return true;
            if (dept.getParentId() == null || dept.getParentId() == 0) break;
            dept = deptMapper.selectById(dept.getParentId());
        }
        return false;
    }

    // ==================== 词表展开(edit 伞读时兼容, ACL 转换行零迁移) ====================

    static boolean csvHas(String csv, String action) {
        if (csv == null || action == null) return false;
        boolean hasEdit = false, hasRename = false, hasReplace = false;
        for (String p : csv.split(",")) {
            switch (p) {
                case P_EDIT -> hasEdit = true;
                case P_RENAME -> hasRename = true;
                case P_REPLACE -> hasReplace = true;
                default -> { /* 未知动作词：忽略 */ }
            }
        }
        return switch (action) {
            case P_EDIT -> hasEdit || hasRename || hasReplace;
            case P_RENAME -> hasEdit || hasRename;
            case P_REPLACE -> hasEdit || hasReplace;
            default -> csv.contains(",") ? Arrays.asList(csv.split(",")).contains(action) : csv.equals(action);
        };
    }

    private static void mergePerms(List<String> result, String token) {
        if (token != null && !result.contains(token)) result.add(token);
    }

    /** 保留给既有调用方的兼容常量集合 */
    private static final List<String> FOLDER_LEAF_PERMS = List.of(P_VIEW, P_UPLOAD, P_DOWNLOAD, P_RENAME, P_REPLACE, P_SHARE, P_DELETE);

    public static List<String> folderLeafPerms() { return FOLDER_LEAF_PERMS; }
}
