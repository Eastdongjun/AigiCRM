package com.aigicrm.it;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.SqlTypeValue;
import org.springframework.jdbc.core.StatementCreatorUtils;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.sql.PreparedStatement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 【QUALITY-BASE-DELTA-20261208 S2】集成测试的夹具：用应用自己的连接（只有增删改查权限）往真库里放小份的组织 / 人员 / 角色 / 客户，
 * 以及挂在它们下面的联系人、开票、文件、提醒、申请、法布施这些业务行。
 *
 * <p>约定：</p>
 * <ul>
 *   <li>所有夹具的账号、编码、名字都带一个每次运行随机生成的标记，不与库里已有的任何数据撞名；
 *       人员一律叫「IT夹具-标记-用途」，不出现真实姓名。</li>
 *   <li>只用增删改查：权限与应用相同，夹具本身也在顺带验证「这些表应用账号写得动」。</li>
 *   <li>用完按相反顺序整份删除（{@link #cleanup()}），在生产副本上也只删自己建的那些行；
 *       日志除外——只增的表删不掉，写进去就留在库里。</li>
 * </ul>
 */
final class ItFixtures {

    /** 集团 1 = 主集团：业务表的 tenant_id 默认就是 1，夹具都挂在它下面 */
    static final long GROUP = 1L;

    /** 客户生命线事件的业务日期：夹具事件都落在这一天 */
    private static final java.time.LocalDate EVENT_DATE = java.time.LocalDate.of(2026, 1, 1);

    private final JdbcTemplate jdbc;
    private final String tag;
    private final String password;
    private final String passwordHash;
    private final List<Undo> undo = new ArrayList<>();
    private int seq = 0;
    /** 客户创建时间的起点：每份夹具随机取一天里的某一秒，之后每个客户依次加一秒 */
    private final java.time.LocalDateTime createdAtBase =
            java.time.LocalDateTime.of(2026, 1, 1, 0, 0).plusSeconds(new java.security.SecureRandom().nextInt(86_400));

    /** 一条待清理的记录：某张表里按编号删的那一行（权限绑定按角色编号删那几行） */
    private record Undo(String table, long value) {
    }

    /** 被测接口替用例建出来的行会落在的表：cleanup() 的分支里都要有，按编号删。加表时两处一起加 */
    private static final java.util.Set<String> MADE_VIA_API = java.util.Set.of(
            "sys_dept", "sys_role", "sys_position", "sys_position_rule", "sys_permission_rule", "sys_config",
            "sys_org_admin", "sys_user", "sys_user_role", "biz_approval_config", "sys_dict_type", "sys_dict_data", "biz_reminder", "biz_customer",
            "biz_sea_config", "biz_sea_pool", "biz_incentive_record", "biz_incentive_category", "biz_incentive_read",
            "biz_customer_log", "biz_customer_indicator", "biz_customer_share", "biz_customer_event",
            "biz_contact", "biz_invoice", "biz_payment", "biz_customer_stage_amount",
            "biz_recycle_bin", "biz_file", "biz_file_share", "biz_file_folder", "biz_file_version", "biz_upload_session",
            "biz_score_item", "biz_score_entry", "biz_score_participant",
            // 【CUSTOMER-LOG-TASK-TX-DELTA-20261216】写跟进日志带任务：任务是接口替用例建的
            "biz_task",
            // 【TEST-GAP-PC-DEFECTS-DELTA-20261216 5b】发帖带附件：内容带着的附件行是接口替用例建的
            "biz_fabushi_post", "biz_fabushi_post_attachment");

    ItFixtures(JdbcTemplate jdbc, PasswordEncoder passwordEncoder) {
        this.jdbc = jdbc;
        this.tag = UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        this.password = UUID.randomUUID().toString().replace("-", "").substring(0, 16) + "aA1!";
        this.passwordHash = passwordEncoder.encode(password);
    }

    /** 本次夹具的标记：调用方要自己拼一个不撞名的取值时用（比如操作日志的模块名） */
    String tag() {
        return tag;
    }

    /** 夹具账号共用的口令（每次运行随机） */
    String password() {
        return password;
    }

    /** 夹具账号的用户名：调用方只管用途，名字里自动带上标记 */
    String usernameOf(long userId) {
        return jdbc.queryForObject("SELECT username FROM sys_user WHERE id = ?", String.class, userId);
    }

    /** 空库里没有集团：主集团不存在时补一行（生产副本里已经有，不动） */
    void ensureMainGroup() {
        Integer exists = jdbc.queryForObject("SELECT COUNT(*) FROM sys_group WHERE id = ?", Integer.class, GROUP);
        if (exists != null && exists > 0) {
            return;
        }
        jdbc.update("INSERT INTO sys_group (id, group_name, group_code) VALUES (?, ?, ?)",
                GROUP, "IT夹具-主集团-" + tag, "it-group-" + tag);
        undo.add(new Undo("sys_group", GROUP));
    }

    /** 一个集团（空库里没有；生产副本里主集团已有）。返回自增编号 */
    long group(String name) {
        return insert("sys_group",
                "INSERT INTO sys_group (group_name, group_code) VALUES (?, ?)",
                "IT夹具-" + tag + "-" + name, "it-" + tag + "-" + next());
    }

    /** 一个部门：parentId=0 表示没有上级；type 取 OrgScopeResolver 的 TYPE_*（1 公司 / 2 大区 / 3 办事处 / 4 部门） */
    long dept(String name, long parentId, int type) {
        return dept(name, parentId, type, GROUP);
    }

    long dept(String name, long parentId, int type, Long groupId) {
        return insert("sys_dept",
                "INSERT INTO sys_dept (dept_name, dept_code, parent_id, dept_type, status, group_id) VALUES (?, ?, ?, ?, 1, ?)",
                "IT夹具-" + tag + "-" + name, "it-" + tag + "-" + next(), parentId, type, groupId);
    }

    /** 一个在用账号：deptId 是所在部门（可以为空=没有部门），orgId 同它（集团归属从这里推），managerId 是汇报对象 */
    long user(String name, Long deptId, Long officeId, Long managerId) {
        return insert("sys_user",
                "INSERT INTO sys_user (username, password, real_name, dept_id, office_id, org_id, manager_id, status, deleted, "
                        + "pwd_reset_required, perm_version) VALUES (?, ?, ?, ?, ?, ?, ?, 1, 0, 0, 0)",
                "it-" + tag + "-" + next(), passwordHash, "IT夹具-" + tag + "-" + name, deptId, officeId, deptId, managerId);
    }

    void disableUser(long userId) {
        jdbc.update("UPDATE sys_user SET status = 0 WHERE id = ?", userId);
    }

    /** 【PERSON-PICKER-DELTA-20261208】一个在用账号，姓名由调用方指定：选人搜索的拼音用例要让姓名以姓开头，
     *  不能带「IT夹具-」前缀。账号名仍然带标记；姓名用的是编的常见姓名，不是任何真实的人 */
    long userNamed(String realName, Long deptId, Long officeId, Long managerId) {
        return insert("sys_user",
                "INSERT INTO sys_user (username, password, real_name, dept_id, office_id, org_id, manager_id, status, deleted, "
                        + "pwd_reset_required, perm_version) VALUES (?, ?, ?, ?, ?, ?, ?, 1, 0, 0, 0)",
                "it-" + tag + "-" + next(), passwordHash, realName, deptId, officeId, deptId, managerId);
    }

    /** 【PERSON-PICKER-DELTA-20261208】把一个账号标成服务账号（监控、冒烟这类不进选人下拉的账号） */
    void markServiceAccount(long userId) {
        jdbc.update("UPDATE sys_user SET account_kind = 'service' WHERE id = ?", userId);
    }

    void disableDept(long deptId) {
        jdbc.update("UPDATE sys_dept SET status = 0 WHERE id = ?", deptId);
    }

    void softDeleteUser(long userId) {
        jdbc.update("UPDATE sys_user SET deleted = 1 WHERE id = ?", userId);
    }

    /** 一个角色：dataScope 是没配权限中心档位时的兜底档；权限中心的配置行按角色编码挂 */
    Role role(String name, String dataScope) {
        String code = "it-" + tag + "-" + next();
        long id = insert("sys_role",
                "INSERT INTO sys_role (role_name, role_code, data_scope, status, group_id) VALUES (?, ?, ?, 1, 1)",
                "IT夹具-" + tag + "-" + name, code, dataScope);
        return new Role(id, code);
    }

    void grantRole(long userId, Role role) {
        insert("sys_user_role", "INSERT INTO sys_user_role (user_id, role_id) VALUES (?, ?)", userId, role.id());
    }

    /** 把一个功能权限码授给角色：这个码在菜单表里有几行就绑几行。菜单表里没有这个码时直接报错——
     *  否则授权悄悄落空，用例会在「其实没有权限」的状态下跑 */
    void grantPermission(Role role, String permission) {
        int bound = jdbc.update("INSERT INTO sys_role_menu (role_id, menu_id) SELECT ?, id FROM sys_menu WHERE permission = ?",
                role.id(), permission);
        if (bound == 0) {
            throw new IllegalStateException("菜单表里没有权限码 " + permission + "，角色 " + role.code() + " 没有绑到任何菜单");
        }
        undo.add(new Undo("sys_role_menu", role.id()));
    }

    /** 权限中心的档位配置行（角色级） */
    void roleScope(Role role, String module, String action, String level, String anchor) {
        scope("ROLE", role.code(), module, action, level, anchor);
    }

    /** 权限中心的档位配置行（用户级：优先级高于岗位级与角色级） */
    void userScope(long userId, String module, String action, String level, String anchor) {
        scope("USER", String.valueOf(userId), module, action, level, anchor);
    }

    /** 权限中心的档位配置行（岗位级） */
    void positionScope(long positionId, String module, String action, String level, String anchor) {
        scope("POSITION", String.valueOf(positionId), module, action, level, anchor);
    }

    void scope(String assigneeType, String assigneeKey, String module, String action, String level, String anchor) {
        insert("role_perm_scope",
                "INSERT INTO role_perm_scope (role_code, module, action, scope_level, assignee_type, assignee_key, anchor) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                assigneeKey, module, action, level, assigneeType, assigneeKey, anchor);
    }

    /** 一个岗位：orgId 是岗位挂的组织（集团归属可从这里推），可以为空 */
    long position(String name, Long orgId) {
        return insert("sys_position",
                "INSERT INTO sys_position (name, code, org_id, group_id, status) VALUES (?, ?, ?, 1, 1)",
                "IT夹具-" + tag + "-" + name, "it-" + tag + "-" + next(), orgId);
    }

    void disablePosition(long positionId) {
        jdbc.update("UPDATE sys_position SET status = 0 WHERE id = ?", positionId);
    }

    /** 用户级的数据范围覆盖（只在不配权限中心档位时参与并集） */
    void overrideDataScope(long userId, String level) {
        jdbc.update("UPDATE sys_user SET data_scope_override = ? WHERE id = ?", level, userId);
    }

    void assignPosition(long userId, long positionId) {
        insert("sys_user_position",
                "INSERT INTO sys_user_position (user_id, position_id, is_primary) VALUES (?, ?, 0)", userId, positionId);
    }

    /** 【FIELD-FILTER-ADVICE-FIX-DELTA-20261211】一条启用的「字段可见性」规则，绑在岗位上——应用装载登录人时按岗位取规则。
     *  ruleValue 是规则取值的原样文本，比如 {"hidden":["address"]} */
    void fieldRule(long positionId, String ruleValue) {
        rule(positionId, "field_visible", "customer", ruleValue);
    }

    /** 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 完整环境的钉】一条启用的权限规则，绑在岗位上。
     *  type 是规则类型（field_visible / action_control …），entity 是 target_entity，ruleValue 是规则取值的原样文本 */
    void rule(long positionId, String type, String entity, String ruleValue) {
        long ruleId = insert("sys_permission_rule",
                "INSERT INTO sys_permission_rule (name, code, target_entity, rule_type, rule_value, status) "
                        + "VALUES (?, ?, ?, ?, ?, 1)",
                "IT夹具-" + tag + "-" + type, "it-" + tag + "-rule-" + next(), entity, type, ruleValue);
        insert("sys_position_rule", "INSERT INTO sys_position_rule (position_id, rule_id) VALUES (?, ?)",
                positionId, ruleId);
    }

    /** 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 完整环境的钉】一条启用的权限规则，不绑给任何人——被测接口自己绑。
     *  type 是规则类型，entity 是 target_entity，ruleValue 是规则取值的原样文本，priority 是「按优先级排」的读接口用的。返回规则编号 */
    long freeRule(String type, String entity, String ruleValue, int priority) {
        return insert("sys_permission_rule",
                "INSERT INTO sys_permission_rule (name, code, target_entity, rule_type, rule_value, priority, status) "
                        + "VALUES (?, ?, ?, ?, ?, ?, 1)",
                "IT夹具-" + tag + "-" + type, "it-" + tag + "-rule-" + next(), entity, type, ruleValue, priority);
    }

    /** 「自定义组织」档位勾选的组织：includeChildren=true 时连同下级一起 */
    void customOrg(Role role, long orgId, boolean includeChildren) {
        insert("sys_role_org",
                "INSERT INTO sys_role_org (role_id, org_id, include_children) VALUES (?, ?, ?)",
                role.id(), orgId, includeChildren ? 1 : 0);
    }

    /** 一个客户：ownerId 是负责人；deptId / officeId / regionId 是客户归属的组织（按组织锚定时用）。
     *  创建时间在每份夹具内互不相同：列表按它倒序排，值并列时翻页会漏行（BUG-20261208-002），
     *  那个问题单独有一条用例去钉，其余用例不希望被它搅扰。 */
    long customer(String name, long ownerId, long deptId, Long officeId, Long regionId) {
        return insert("biz_customer",
                "INSERT INTO biz_customer (customer_code, customer_name, owner_id, dept_id, office_id, region_id, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                "IT" + tag + next(), "IT夹具-" + tag + "-" + name, ownerId, deptId, officeId, regionId,
                createdAtBase.plusSeconds(seq));
    }

    /** 把客户的创建时间钉成指定值：验「同一时刻批量创建」的场景用 */
    void pinCustomerCreatedAt(long customerId, java.time.LocalDateTime createdAt) {
        jdbc.update("UPDATE biz_customer SET created_at = ? WHERE id = ?", createdAt, customerId);
    }

    void softDeleteCustomer(long customerId) {
        jdbc.update("UPDATE biz_customer SET deleted = 1 WHERE id = ?", customerId);
    }

    /** 改客户状态：normal 在用 / sea 公海 / archived 归档 */
    void setCustomerStatus(long customerId, String status) {
        jdbc.update("UPDATE biz_customer SET status = ? WHERE id = ?", status, customerId);
    }

    /** 客户编号（导出文件里没有内部编号，只能按它对账） */
    String customerCodeOf(long customerId) {
        return jdbc.queryForObject("SELECT customer_code FROM biz_customer WHERE id = ?", String.class, customerId);
    }

    /** 一条联系人 */
    long contact(long customerId, String name, String phone) {
        return insert("biz_contact",
                "INSERT INTO biz_contact (customer_id, name, position, phone, remark) VALUES (?, ?, ?, ?, ?)",
                customerId, name, "IT夹具-" + tag + "-职务", phone, "IT夹具");
    }

    /** 一张开票记录（状态、来源用库里的默认值） */
    long invoice(long customerId, java.time.LocalDate invoiceDate, String invoiceNumber, java.math.BigDecimal amount) {
        return insert("biz_invoice",
                "INSERT INTO biz_invoice (customer_id, invoice_date, invoice_number, invoice_type, amount) VALUES (?, ?, ?, ?, ?)",
                customerId, invoiceDate, invoiceNumber, "IT夹具-" + tag + "-类型", amount);
    }

    /** 一笔回款（状态、来源用库里的默认值） */
    long payment(long customerId, java.time.LocalDate paymentDate, java.math.BigDecimal amount) {
        return insert("biz_payment",
                "INSERT INTO biz_payment (customer_id, payment_date, payment_amount, payment_method) VALUES (?, ?, ?, ?)",
                customerId, paymentDate, amount, "IT夹具-" + tag + "-方式");
    }

    /** 一条阶段金额：periodType 是期间类型（年度 / 半年 / 季度…的码） */
    long stageAmount(long customerId, int year, String periodType, java.math.BigDecimal invoiceAmount,
                     java.math.BigDecimal paymentAmount) {
        return insert("biz_customer_stage_amount",
                "INSERT INTO biz_customer_stage_amount (customer_id, period_year, period_type, invoice_amount, payment_amount) "
                        + "VALUES (?, ?, ?, ?, ?)",
                customerId, year, periodType, invoiceAmount, paymentAmount);
    }

    /** 一条操作日志，创建时间由调用方指定。不登记清理——日志表只增（见 {@link #cleanup()}），所以只能往用完即弃的库里写 */
    long logRow(long userId, String username, String module, String detail, java.time.LocalDateTime createdAt) {
        return insertRow("sys_log", false,
                "INSERT INTO sys_log (user_id, username, module, action, target_type, detail, created_at) VALUES (?, ?, ?, ?, ?, ?, ?)",
                userId, username, module, "IT夹具", "IT夹具", detail, createdAt);
    }

    /** 一条文件记录：只是清单里的一行，磁盘上没有对应的文件。scope 取 private / public / incentive / fabushi */
    long file(long uploaderId, String scope, String name, java.time.LocalDateTime createdAt) {
        return insert("biz_file",
                "INSERT INTO biz_file (file_name, oss_key, uploader_id, file_scope, created_at) VALUES (?, ?, ?, ?, ?)",
                name, "it/" + tag + "/" + next() + ".bin", uploaderId, scope, createdAt);
    }

    /** 一条「分享给某人」的记录 */
    long fileShare(long fileId, long sharedByUserId, long sharedToUserId) {
        return insert("biz_file_share",
                "INSERT INTO biz_file_share (file_id, shared_to_user_id, shared_by_user_id) VALUES (?, ?, ?)",
                fileId, sharedToUserId, sharedByUserId);
    }

    /** 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 完整环境的钉】一条客户的跟进日志：logType 是「IT夹具」，content 由调用方给 */
    long customerLog(long customerId, long userId, String content) {
        return insert("biz_customer_log",
                "INSERT INTO biz_customer_log (customer_id, user_id, log_type, content) VALUES (?, ?, ?, ?)",
                customerId, userId, "IT夹具-" + tag, content);
    }

    /** 同上：一条「客户分享给某人」的记录 */
    long customerShare(long customerId, long sharedByUserId, long sharedToUserId) {
        return insert("biz_customer_share",
                "INSERT INTO biz_customer_share (customer_id, shared_to_user_id, shared_by_user_id) VALUES (?, ?, ?)",
                customerId, sharedToUserId, sharedByUserId);
    }

    /** 同上：客户生命线上的一条事件（eventType 是 created / invoice_adv / released 这类码；createdBy 可以为空） */
    long customerEvent(long customerId, String eventType, String detail, Long createdBy) {
        return insert("biz_customer_event",
                "INSERT INTO biz_customer_event (customer_id, event_type, event_date, detail, created_by) VALUES (?, ?, ?, ?, ?)",
                customerId, eventType, EVENT_DATE, detail, createdBy);
    }

    /** 同上：客户的一条客情指标（各项评分、是否核心都由调用方给） */
    long customerIndicator(long customerId, int relationshipScore, int isCore) {
        return insert("biz_customer_indicator",
                "INSERT INTO biz_customer_indicator (customer_id, relationship_score, is_core) VALUES (?, ?, ?)",
                customerId, relationshipScore, isCore);
    }

    /** 同上：一个启用着的公海池，覆盖 officeId 这一个办事处（释放客户时按「客户的办事处在不在池的范围里」找池） */
    long seaConfig(String poolName, long officeId) {
        return insert("biz_sea_config",
                "INSERT INTO biz_sea_config (pool_name, region_ids, status) VALUES (?, ?, 1)",
                "IT夹具-" + tag + "-" + poolName, String.valueOf(officeId));
    }

    /** 一条提醒：类型「到期」、状态「待处理」 */
    long reminder(long customerId, long ownerId, java.time.LocalDateTime createdAt) {
        return insert("biz_reminder",
                "INSERT INTO biz_reminder (customer_id, owner_id, reminder_type, status, created_at) VALUES (?, ?, ?, ?, ?)",
                customerId, ownerId, "expire", "pending", createdAt);
    }

    /** 一张申请单：type 是审批类型（claim 捞取 / transfer 转移 / extend 延期 / storage 暂存），状态「待审批」 */
    long approval(long applicantId, String type, java.time.LocalDateTime createdAt) {
        return insert("biz_approval",
                "INSERT INTO biz_approval (approval_code, approval_type, applicant_id, status, created_at) VALUES (?, ?, ?, ?, ?)",
                "IT" + tag + next(), type, applicantId, "pending", createdAt);
    }

    /** 一本已通过审核的书 */
    long fabushiBook(long createdBy, String title, java.time.LocalDateTime createdAt) {
        return insert("biz_fabushi_book",
                "INSERT INTO biz_fabushi_book (category_code, title, created_by, status, created_at) VALUES (?, ?, ?, ?, ?)",
                "it-" + tag, title, createdBy, "approved", createdAt);
    }

    /** 一条已发布的内容：scopeType 取 songdu / suishi / zaidu */
    long fabushiPost(long userId, String scopeType, String title, java.time.LocalDateTime createdAt) {
        return insert("biz_fabushi_post",
                "INSERT INTO biz_fabushi_post (scope_type, user_id, title, status, created_at) VALUES (?, ?, ?, ?, ?)",
                scopeType, userId, title, "published", createdAt);
    }

    /** 【FABUSHI-FILE-DELETE-GUARD-DELTA-20261218】内容的一条附件：fileType 取 image / audio / video。要在它挂的内容和文件之后建 */
    long fabushiPostAttachment(long postId, String fileType, long fileId) {
        return insert("biz_fabushi_post_attachment",
                "INSERT INTO biz_fabushi_post_attachment (post_id, file_type, file_id, sort_order) VALUES (?, ?, ?, 0)",
                postId, fileType, fileId);
    }

    /** 【FABUSHI-DELTA-20261212 C10】一条评论：type 取 text / highlight / audio；语音评论给 audioFileId，其余给 null。
     *  要在它挂的内容和录音文件之后建（收尾时后建的先删） */
    long fabushiComment(long postId, long userId, String type, Long audioFileId) {
        return insert("biz_fabushi_comment",
                "INSERT INTO biz_fabushi_comment (post_id, user_id, type, content, audio_file_id) VALUES (?, ?, ?, ?, ?)",
                postId, userId, type, "IT夹具-" + tag + "-评论", audioFileId);
    }

    /** 【FABUSHI-DELTA-20261212 C10】一条复诵。要在它挂的内容和录音文件之后建（收尾时后建的先删） */
    long fabushiRecitation(long postId, long userId, long audioFileId) {
        return insert("biz_fabushi_recitation",
                "INSERT INTO biz_fabushi_recitation (post_id, user_id, audio_file_id, duration_seconds) VALUES (?, ?, ?, ?)",
                postId, userId, audioFileId, 3);
    }

    /** 把客户改成没有负责人（这样的客户对所有人可见） */
    void unownCustomer(long customerId) {
        jdbc.update("UPDATE biz_customer SET owner_id = NULL WHERE id = ?", customerId);
    }

    /** 【P0 2026-12-09】一张挂了客户、状态由调用方给的申请单；customerId 可以为空 */
    long approvalOf(long applicantId, Long customerId, String type, String status, java.time.LocalDateTime createdAt) {
        return insert("biz_approval",
                "INSERT INTO biz_approval (approval_code, approval_type, applicant_id, customer_id, status, created_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                "IT" + tag + next(), type, applicantId, customerId, status, createdAt);
    }

    /** 【P0 2026-12-09】一个审批节点：nodeOrder 是节点顺序，action 取 approve / reject，operatedAt 是审批时间 */
    long approvalNode(long approvalId, long approverId, int nodeOrder, String action, java.time.LocalDateTime operatedAt) {
        return insert("biz_approval_node",
                "INSERT INTO biz_approval_node (approval_id, approver_id, node_order, action, operated_at) VALUES (?, ?, ?, ?, ?)",
                approvalId, approverId, nodeOrder, action, operatedAt);
    }

    /** 【P0 2026-12-09】一个激励分类（父级 0 = 四项大类） */
    long incentiveCategory(String name) {
        return insert("biz_incentive_category",
                "INSERT INTO biz_incentive_category (parent_id, category_name, category_code) VALUES (0, ?, ?)",
                "IT夹具-" + tag + "-" + name, "it-" + tag + "-" + next());
    }

    /** 【P0 2026-12-09】一条激励记录。slots 是五个佐证槽位里存的原始字符串（应用写进去的是编号组成的数组文本，
     *  旧数据是逗号串），null 表示这一槽没有文件；customerId 与 period 可以为空 */
    long incentiveRecord(long userId, long categoryId, Long customerId, String period, IncentiveSlots slots, int score) {
        return insert("biz_incentive_record",
                "INSERT INTO biz_incentive_record (user_id, category_id, customer_id, period, file_id, file_pre_id, file_mid_id, "
                        + "file_post_id, file_track_id, score) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                userId, categoryId, customerId, period, slots.fileId(), slots.filePreId(), slots.fileMidId(),
                slots.filePostId(), slots.fileTrackId(), score);
    }

    /** 把一条激励记录标成已删除（进了回收站） */
    void softDeleteIncentiveRecord(long recordId) {
        jdbc.update("UPDATE biz_incentive_record SET deleted = 1 WHERE id = ?", recordId);
    }

    /** 把一条激励记录挪到别的集团（tenant_id） */
    void moveIncentiveRecordToGroup(long recordId, long groupId) {
        jdbc.update("UPDATE biz_incentive_record SET tenant_id = ? WHERE id = ?", groupId, recordId);
    }

    /** 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 完整环境的钉】一个人的激励专项授权行：这张表按人一行、没有自增编号，
     *  所以不走 {@link #insert}（它要拿自增编号），直接写、登记成「按人删」。canEdit / canDelete 是不是给了「编辑 / 删除他人记录」 */
    void incentiveGrant(long userId, boolean canEdit, boolean canDelete) {
        jdbc.update("INSERT INTO biz_incentive_grant (user_id, can_edit, can_delete) VALUES (?, ?, ?)",
                userId, canEdit ? 1 : 0, canDelete ? 1 : 0);
        undo.add(new Undo("biz_incentive_grant", userId));
    }

    /** 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 完整环境的钉】一条公海池记录：客户、池、原负责人、进入原因、进入时间、状态
     *  （available 待捞取 / claimed 已捞取 …）都由调用方给 */
    long seaPool(long customerId, long poolId, long originalOwnerId, String enterReason,
                 java.time.LocalDateTime enterDate, String status) {
        return insert("biz_sea_pool",
                "INSERT INTO biz_sea_pool (customer_id, pool_id, original_owner_id, enter_reason, enter_date, status) "
                        + "VALUES (?, ?, ?, ?, ?, ?)",
                customerId, poolId, originalOwnerId, enterReason, enterDate, status);
    }

    /** 一条激励记录的五个佐证槽位里存的原始字符串 */
    record IncentiveSlots(String fileId, String filePreId, String fileMidId, String filePostId, String fileTrackId) {
        static final IncentiveSlots NONE = new IncentiveSlots(null, null, null, null, null);
    }

    /** 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 完整环境的钉】登记一行不是夹具插进去、而是被测接口替用例建出来的数据
     *  （通过接口新建的审批配置、字典、角色……），cleanup() 一并删掉。只能登记 cleanup() 认识的表——登记时就查，晚报不如早报 */
    void cleanupLater(String table, long id) {
        if (!MADE_VIA_API.contains(table)) {
            throw new IllegalStateException("cleanup() 还不认识这张表（或者它不是按编号删的）: " + table);
        }
        undo.add(new Undo(table, id));
    }

    /** 按相反顺序删掉本次建的全部夹具。
     *
     *  <p>删不掉的只有日志：{@code sys_audit_log} 在库一级是只增的（触发器拒绝 DELETE，2026-12-08 实测错误码 1644），
     *  生产库的 {@code sys_log} 也带同样的保护。夹具账号登录、导出时应用替它们写的日志会留在库里——
     *  所以集成测试只能对着用完即弃的库或本机副本跑，不能连任何真实环境。</p> */
    void cleanup() {
        for (int i = undo.size() - 1; i >= 0; i--) {
            Undo step = undo.get(i);
            switch (step.table()) {
                case "sys_group" -> jdbc.update("DELETE FROM sys_group WHERE id = ?", step.value());
                case "sys_dept" -> jdbc.update("DELETE FROM sys_dept WHERE id = ?", step.value());
                case "sys_user" -> {
                    // 选人组件的「最近」是应用替这个人写的（PERSON-PICKER-DELTA-20261208），先清掉再删人
                    jdbc.update("DELETE FROM sys_user_pick_recent WHERE user_id = ? OR picked_user_id = ?",
                            step.value(), step.value());
                    // 任职行（sys_employment）也是应用替这个人写的：经接口新建人员、改他的角色或部门时落行。人删了它不会跟着走，一并清掉
                    jdbc.update("DELETE FROM sys_employment WHERE user_id = ?", step.value());
                    jdbc.update("DELETE FROM sys_user WHERE id = ?", step.value());
                }
                case "sys_role" -> jdbc.update("DELETE FROM sys_role WHERE id = ?", step.value());
                case "sys_position" -> jdbc.update("DELETE FROM sys_position WHERE id = ?", step.value());
                case "role_perm_scope" -> jdbc.update("DELETE FROM role_perm_scope WHERE id = ?", step.value());
                case "sys_role_org" -> jdbc.update("DELETE FROM sys_role_org WHERE id = ?", step.value());
                case "sys_user_role" -> jdbc.update("DELETE FROM sys_user_role WHERE id = ?", step.value());
                case "sys_user_position" -> jdbc.update("DELETE FROM sys_user_position WHERE id = ?", step.value());
                case "sys_position_rule" -> jdbc.update("DELETE FROM sys_position_rule WHERE id = ?", step.value());
                case "sys_permission_rule" -> jdbc.update("DELETE FROM sys_permission_rule WHERE id = ?", step.value());
                case "biz_customer" -> jdbc.update("DELETE FROM biz_customer WHERE id = ?", step.value());
                case "biz_contact" -> jdbc.update("DELETE FROM biz_contact WHERE id = ?", step.value());
                case "biz_invoice" -> jdbc.update("DELETE FROM biz_invoice WHERE id = ?", step.value());
                case "biz_payment" -> jdbc.update("DELETE FROM biz_payment WHERE id = ?", step.value());
                case "biz_customer_stage_amount" -> jdbc.update("DELETE FROM biz_customer_stage_amount WHERE id = ?", step.value());
                case "biz_file" -> jdbc.update("DELETE FROM biz_file WHERE id = ?", step.value());
                case "biz_file_share" -> jdbc.update("DELETE FROM biz_file_share WHERE id = ?", step.value());
                case "biz_reminder" -> jdbc.update("DELETE FROM biz_reminder WHERE id = ?", step.value());
                case "biz_approval" -> jdbc.update("DELETE FROM biz_approval WHERE id = ?", step.value());
                case "biz_fabushi_book" -> jdbc.update("DELETE FROM biz_fabushi_book WHERE id = ?", step.value());
                case "biz_fabushi_post" -> jdbc.update("DELETE FROM biz_fabushi_post WHERE id = ?", step.value());
                case "biz_fabushi_comment" -> jdbc.update("DELETE FROM biz_fabushi_comment WHERE id = ?", step.value());
                case "biz_fabushi_recitation" -> jdbc.update("DELETE FROM biz_fabushi_recitation WHERE id = ?", step.value());
                case "biz_fabushi_post_attachment" -> jdbc.update("DELETE FROM biz_fabushi_post_attachment WHERE id = ?", step.value());
                case "biz_approval_node" -> jdbc.update("DELETE FROM biz_approval_node WHERE id = ?", step.value());
                case "biz_incentive_record" -> jdbc.update("DELETE FROM biz_incentive_record WHERE id = ?", step.value());
                case "biz_incentive_category" -> jdbc.update("DELETE FROM biz_incentive_category WHERE id = ?", step.value());
                // 已读标记是应用经接口替人写的：它带着指向记录的外键，得排在记录前面删（后登记的先删，所以用例里标记之后要登记一下）
                case "biz_incentive_read" -> jdbc.update("DELETE FROM biz_incentive_read WHERE record_id = ?", step.value());
                case "biz_incentive_grant" -> jdbc.update("DELETE FROM biz_incentive_grant WHERE user_id = ?", step.value());
                // 客户名下这几张表带着指向客户的外键：得排在客户前面删（后登记的先删，所以用例里经接口写完客户名下的东西要登记一下）
                case "biz_customer_log" -> jdbc.update("DELETE FROM biz_customer_log WHERE id = ?", step.value());
                case "biz_customer_indicator" -> jdbc.update("DELETE FROM biz_customer_indicator WHERE id = ?", step.value());
                case "biz_customer_share" -> jdbc.update("DELETE FROM biz_customer_share WHERE id = ?", step.value());
                case "biz_customer_event" -> jdbc.update("DELETE FROM biz_customer_event WHERE id = ?", step.value());
                case "biz_approval_config" -> jdbc.update("DELETE FROM biz_approval_config WHERE id = ?", step.value());
                case "sys_dict_type" -> jdbc.update("DELETE FROM sys_dict_type WHERE id = ?", step.value());
                case "sys_dict_data" -> jdbc.update("DELETE FROM sys_dict_data WHERE id = ?", step.value());
                case "sys_config" -> jdbc.update("DELETE FROM sys_config WHERE id = ?", step.value());
                case "sys_org_admin" -> jdbc.update("DELETE FROM sys_org_admin WHERE id = ?", step.value());
                case "biz_recycle_bin" -> jdbc.update("DELETE FROM biz_recycle_bin WHERE id = ?", step.value());
                case "biz_file_folder" -> jdbc.update("DELETE FROM biz_file_folder WHERE id = ?", step.value());
                case "biz_file_version" -> jdbc.update("DELETE FROM biz_file_version WHERE id = ?", step.value());
                case "biz_upload_session" -> jdbc.update("DELETE FROM biz_upload_session WHERE id = ?", step.value());
                case "biz_score_item" -> jdbc.update("DELETE FROM biz_score_item WHERE id = ?", step.value());
                case "biz_score_entry" -> jdbc.update("DELETE FROM biz_score_entry WHERE id = ?", step.value());
                case "biz_score_participant" -> jdbc.update("DELETE FROM biz_score_participant WHERE id = ?", step.value());
                case "biz_task" -> jdbc.update("DELETE FROM biz_task WHERE id = ?", step.value());
                case "biz_sea_pool" -> jdbc.update("DELETE FROM biz_sea_pool WHERE id = ?", step.value());
                case "biz_sea_config" -> jdbc.update("DELETE FROM biz_sea_config WHERE id = ?", step.value());
                // 权限绑定是按角色整批插进去的，没有逐行的编号，按角色删
                case "sys_role_menu" -> jdbc.update("DELETE FROM sys_role_menu WHERE role_id = ?", step.value());
                default -> throw new IllegalStateException("不认识的夹具表: " + step.table());
            }
        }
        undo.clear();
    }

    private String next() {
        seq = seq + 1;
        return String.format("%03d", seq);
    }

    private long insert(String table, String sql, Object... args) {
        return insertRow(table, true, sql, args);
    }

    /** cleanUpAfterwards=false 的表不登记清理（只增的日志表） */
    private long insertRow(String table, boolean cleanUpAfterwards, String sql, Object... args) {
        KeyHolder key = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, new String[]{"id"});
            for (int i = 0; i < args.length; i++) {
                StatementCreatorUtils.setParameterValue(ps, i + 1, SqlTypeValue.TYPE_UNKNOWN, args[i]);
            }
            return ps;
        }, key);
        Number generated = key.getKey();
        if (generated == null || generated.longValue() <= 0) {
            throw new IllegalStateException("夹具没有拿到自增编号: " + table);
        }
        if (cleanUpAfterwards) {
            undo.add(new Undo(table, generated.longValue()));
        }
        return generated.longValue();
    }

    /** 角色：编号与编码（权限中心的配置行按编码挂） */
    record Role(long id, String code) {
    }
}
