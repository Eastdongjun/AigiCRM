package com.aigicrm.architecture;

import com.aigicrm.common.annotation.ActionGuard;
import com.aigicrm.common.engine.ActionGuardAspect;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * 动作守卫的覆盖钉（ACTION-GUARD-COVERAGE-DELTA-20261212）。
 *
 * <p>守卫按「控制器类名推实体、方法算哪个动作」去查规则。「算哪个动作」看方法上的 {@code @ActionGuard}，没标的按方法名前缀推
 * （create / update / delete / export / import / upload …）。名字不在前缀里、又没标的写接口，规则管不着——以前没有任何检查，
 * 所以盖不到多少没人知道（2026-12-12 盘出来 85 个）。这里钉三件事，纯静态扫描，不起应用：</p>
 * <ul>
 *   <li>每个写接口（POST / PUT / DELETE / PATCH）都要被守卫认得，或者在下面两份清单里；清单和实际的必须<b>恰好相等</b>——
 *       新增一个没标的写接口会红，补上一个缺口却没从清单里删也会红（只许减不许增）；</li>
 *   <li>标了 {@code @ActionGuard} 的接口各算什么动作，和 {@link #DECLARED_ACTIONS} 逐个相等（动作只能是规则认得的那 6 个）——
 *       前一条只看「认不认得」，标错了动作它发现不了；</li>
 *   <li>GET 接口里会被守卫当成动作的（下载、导出，和名字像写操作的读接口）都在登记过的清单里，连算成的动作一起比。</li>
 * </ul>
 *
 * <p>清单怎么维护：补一个缺口 = 在方法上标 {@code @ActionGuard}、从 KNOWN_GAPS 里删一行、在 DECLARED_ACTIONS 里加一行、
 * 改 {@code docs/TECH_DEBT.md} 的登记。两份清单的每一行在 {@code docs/TECH_DEBT.md}「动作守卫盖不到的写接口」里都有归类建议。</p>
 */
class ActionGuardCoverageTest {

    /** 不归守卫管的写接口：登录、改自己的密码这类自服务的入口，本来就不该按「实体的新建 / 编辑 / 删除」去禁 */
    private static final Set<String> OUTSIDE_THE_GUARD = Set.of(
            // 登录、登出、切换集团、找回密码三步：匿名或自服务，登录日志由 AuthController 自己记
            "AuthController.login", "AuthController.logout", "AuthController.switchGroup",
            "AuthController.forgotPasswordLookup", "AuthController.forgotPasswordSendCode", "AuthController.forgotPasswordReset",
            // 改自己的密码、管理员给人重置密码
            "SysUserController.changePassword", "SysUserController.resetPassword",
            // 自服务的草稿、选人「最近」
            "FormDraftController.forceSave", "PersonPickerController.recordRecent");

    /** 已知缺口：守卫管不着的写接口，该算什么动作等逐类定。定一个、标一个 @ActionGuard、从这里删一行 */
    private static final Set<String> KNOWN_GAPS = Set.of(
            // 文件回收站
            "FileRecycleController.restoreFile", "FileRecycleController.purgeFile",
            "FileRecycleController.restoreFolder", "FileRecycleController.purgeFolder",
            "FileRecycleController.batchRestore", "FileRecycleController.batchPurge",
            // 文件夹的授权
            "FolderAclController.setDownloadable", "FolderAclController.renewTypeDefault",
            // 离职交接、组织调动
            "LifecycleController.handover", "LifecycleController.orgMove", "LifecycleController.transferApprover",
            "LifecycleController.approve", "LifecycleController.reject", "LifecycleController.rollback",
            // 演示数据
            "OnboardingController.seedDemo",
            // 系统管理员的回收站
            "RecycleController.restoreCustomer", "RecycleController.hardDeleteCustomer",
            "RecycleController.restoreUser", "RecycleController.hardDeleteUser",
            "RecycleController.restoreTask", "RecycleController.hardDeleteTask",
            "RecycleController.restoreReminder", "RecycleController.hardDeleteReminder",
            "RecycleController.restoreIncentive", "RecycleController.hardDeleteIncentive",
            "RecycleController.restoreFile", "RecycleController.hardDeleteFile",
            "RecycleController.restoreFolder", "RecycleController.hardDeleteFolder",
            "RecycleController.purgeFiles", "RecycleController.restoreBook", "RecycleController.hardDeleteBook",
            // 积分
            "ScoreController.batchSave",
            // 法布施
            "FabushiActivityController.join", "FabushiActivityController.end",
            "FabushiBookController.submit", "FabushiBookController.approve", "FabushiBookController.reject",
            "FabushiBookController.disable", "FabushiBookController.attachPdf",
            "FabushiPostController.restoreDeleted", "FabushiPostController.offline", "FabushiPostController.restore",
            "FabushiPostController.toggleLike",
            "FabushiReadController.markRead",
            "FabushiReadingController.batchShelf", "FabushiReadingController.renameGroup",
            "FabushiSectionController.selfCreate",
            // 激励
            "IncentiveController.markRead",
            "IncentivePermissionController.grant", "IncentivePermissionController.revoke",
            // 任务
            "TaskController.complete", "TaskController.cancel", "TaskController.transfer",
            // 客户
            "CustomerController.archive", "CustomerController.restore", "CustomerController.release",
            // 审批
            "ApprovalController.submit", "ApprovalController.transferNode",
            "ApprovalController.approve", "ApprovalController.reject");

    /** 标了 {@code @ActionGuard} 的接口各算什么动作：「控制器.方法」→ 动作。2026-12-12 定的 14 个；哪个接口算什么是逐个定下来的
     *  （见 docs/TECH_DEBT.md），改一个词就要改这里 */
    private static final Map<String, String> DECLARED_ACTIONS = Map.ofEntries(
            Map.entry("FileController.renameFolder", ActionGuard.EDIT), Map.entry("FileController.renameFile", ActionGuard.EDIT),
            Map.entry("FileController.replaceFile", ActionGuard.EDIT), Map.entry("FileController.rollbackToVersion", ActionGuard.EDIT),
            Map.entry("FileController.shareFile", ActionGuard.EDIT), Map.entry("FileController.batchDelete", ActionGuard.DELETE),
            Map.entry("FileController.batchDownload", ActionGuard.EXPORT), Map.entry("FileController.chunkInit", ActionGuard.UPLOAD),
            Map.entry("FileController.chunkPut", ActionGuard.UPLOAD), Map.entry("FileController.chunkComplete", ActionGuard.UPLOAD),
            Map.entry("SysPositionController.assignUserPositions", ActionGuard.EDIT),
            Map.entry("ReminderController.process", ActionGuard.EDIT), Map.entry("ReminderController.ensureExpiring", ActionGuard.CREATE),
            Map.entry("SysConfigController.batchUpdate", ActionGuard.EDIT));

    /** GET 接口里会被守卫当成动作的：「控制器.方法」→ 算成的动作。前 13 个是合理的（下载、导出、取票）；
     *  后 12 个是误伤——方法名以 deleted 开头的读接口被算成「删除」，等定（见 docs/TECH_DEBT.md） */
    private static final Map<String, String> GUARDED_READS = Map.ofEntries(
            Map.entry("FileController.download", "export"), Map.entry("FileController.downloadById", "export"),
            Map.entry("FileController.downloadPublic", "export"), Map.entry("FileController.downloadVersion", "export"),
            Map.entry("FileController.downloadToken", "export"),
            Map.entry("CustomerController.export", "export"), Map.entry("CustomerController.downloadTemplate", "export"),
            Map.entry("SeaController.export", "export"), Map.entry("ScoreController.exportGrid", "export"),
            Map.entry("FabushiStatsController.export", "export"), Map.entry("RecycleExportController.download", "export"),
            Map.entry("FileH5UploadController.uploadTicket", "upload"), Map.entry("FabushiUploadTicketController.uploadTicket", "upload"),
            // 误伤的 12 个
            Map.entry("RecycleController.deletedCustomers", "delete"), Map.entry("RecycleController.deletedCustomerDetail", "delete"),
            Map.entry("RecycleController.deletedUsers", "delete"), Map.entry("RecycleController.deletedUserDetail", "delete"),
            Map.entry("RecycleController.deletedTasks", "delete"), Map.entry("RecycleController.deletedReminders", "delete"),
            Map.entry("RecycleController.deletedIncentives", "delete"), Map.entry("RecycleController.deletedFiles", "delete"),
            Map.entry("RecycleController.deletedFileDetail", "delete"), Map.entry("RecycleController.deletedFolders", "delete"),
            Map.entry("RecycleController.deletedBooks", "delete"),
            Map.entry("FabushiPostController.deletedPage", "delete"));

    @Test
    void everyWriteEndpoint_isRecognisedByTheGuard_orIsRegistered() {
        List<Method> writes = ControllerEndpoints.writeMethods();
        assertFalse(writes.isEmpty(), "一个写接口都没扫到：类扫描失效了（ArchUnit 的导入、controller 包名）");

        Set<String> unrecognised = new TreeSet<>();
        for (Method write : writes) {
            if (ActionGuardAspect.resolveAction(write) == null) {
                unrecognised.add(key(write));
            }
        }

        Set<String> registered = new TreeSet<>(KNOWN_GAPS);
        registered.addAll(OUTSIDE_THE_GUARD);
        assertEquals(registered, unrecognised, () -> "守卫管不着的写接口和登记的不一样（写接口共 " + writes.size() + " 个，管不着 "
                + unrecognised.size() + " 个）。登记里有、实际没有的 = 这个缺口已经补上了：从 KNOWN_GAPS 里删掉它。"
                + "实际有、登记里没有的 = 新缺口：在方法上标 @ActionGuard(\"…\")，或者登记进 KNOWN_GAPS 并写进 docs/TECH_DEBT.md");
    }

    @Test
    void everyDeclaredAction_isRegistered_withItsAction() {
        assertEquals(new TreeMap<>(DECLARED_ACTIONS), annotatedEndpoints(), () -> "标了 @ActionGuard 的接口、各算什么动作，和登记的不一样。"
                + "动作只能是 create / edit / delete / export / import / upload。新标一个接口 = 在 DECLARED_ACTIONS 里加一行；"
                + "改了动作 = 改那一行，并改 docs/TECH_DEBT.md");
    }

    @Test
    void readEndpoints_theGuardTreatsAsAnAction_areTheRegisteredOnes() {
        Map<String, String> guardedReads = new TreeMap<>();
        for (Method endpoint : ControllerEndpoints.endpoints()) {
            String action = ControllerEndpoints.writeMappingName(endpoint) == null ? ActionGuardAspect.resolveAction(endpoint) : null;
            if (action != null) {
                guardedReads.put(key(endpoint), action);
            }
        }

        assertFalse(guardedReads.isEmpty(), "一个会被守卫当成动作的读接口都没有了：前缀规则可能变了，核对一下");
        assertEquals(new TreeMap<>(GUARDED_READS), guardedReads, () -> "GET 接口里会被守卫当成动作的和登记的不一样。"
                + "新增的读接口要是名字像写操作（deleted…、download…），会被规则误拦：登记进来，或者标 @ActionGuard 说清楚；"
                + "登记里有、实际没有的：从 GUARDED_READS 里删掉");
    }

    /** 全部接口里标了 @ActionGuard 的：「控制器.方法」→ 标的动作 */
    private static Map<String, String> annotatedEndpoints() {
        Map<String, String> declared = new TreeMap<>();
        for (Method endpoint : ControllerEndpoints.endpoints()) {
            ActionGuard annotation = endpoint.getAnnotation(ActionGuard.class);
            if (annotation != null) {
                declared.put(key(endpoint), annotation.value());
            }
        }
        return declared;
    }

    private static String key(Method endpoint) {
        return endpoint.getDeclaringClass().getSimpleName() + "." + endpoint.getName();
    }
}
