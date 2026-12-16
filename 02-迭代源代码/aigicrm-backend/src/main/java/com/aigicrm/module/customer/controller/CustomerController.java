package com.aigicrm.module.customer.controller;

import cn.idev.excel.FastExcel;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.common.BusinessException;
import com.aigicrm.common.Result;
import com.aigicrm.module.customer.dto.ContactRequest;
import com.aigicrm.module.customer.dto.ContactResponse;
import com.aigicrm.module.customer.dto.CustomerEventResponse;
import com.aigicrm.module.customer.dto.CustomerImportDTO;
import com.aigicrm.module.customer.dto.CustomerImportResult;
import com.aigicrm.module.customer.dto.CustomerIndicatorRequest;
import com.aigicrm.module.customer.dto.CustomerIndicatorResponse;
import com.aigicrm.module.customer.dto.CustomerLogResponse;
import com.aigicrm.module.customer.dto.CustomerLogWithTaskRequest;
import com.aigicrm.module.customer.dto.CustomerRequest;
import com.aigicrm.module.customer.dto.CustomerResponse;
import com.aigicrm.module.customer.dto.CustomerShareResponse;
import com.aigicrm.module.customer.dto.CustomerWithIndicatorRequest;
import com.aigicrm.module.customer.dto.InvoiceResponse;
import com.aigicrm.module.customer.dto.PaymentResponse;
import com.aigicrm.module.customer.service.CustomerFacade;
import com.aigicrm.module.customer.service.CustomerListFilter;
import com.aigicrm.module.customer.service.CustomerService;
import com.aigicrm.module.sea.service.SeaService;
import com.aigicrm.common.engine.CustomerAccessService;
import com.aigicrm.common.engine.ExportAuditService;
import com.aigicrm.security.SecurityUtils;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;

@RestController
@RequestMapping("/api/customer")
@RequiredArgsConstructor
public class CustomerController {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_FINANCE_VIEW = "finance:view";
    private static final String LIT_CREATEDAT = "createdAt";
    /** 【CUSTOMER-LOG-TASK-TX-DELTA-20261216】写跟进日志时带任务，要的码和 POST /api/task 一样 */
    private static final String LIT_TASK_MANAGE = "task:manage";


    /** 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】碰实体的那几处（列表 / 详情 / 新建 / 编辑 / 组合提交 / 跟进日志 / 生命线 / 指标 / 分享 / 联系人 / 开票 / 回款 / 导出）经这个门面换成 Request / Response */
    private final CustomerFacade customerFacade;
    private final CustomerService customerService;
    private final SeaService seaService;
    private final com.aigicrm.common.idempotency.IdempotencyService idempotencyService;
    private final CustomerAccessService accessService;
    /** 【EXPORT-FIELD-SCOPE-DELTA-20261208】导出留痕(操作日志) */
    private final ExportAuditService exportAuditService;

    // 【2026-09-13 移除「客户文件」功能】原 GET/POST/DELETE /{id}/files 三个端点及其
    // CustomerFileRelationService 依赖已整体删除（用户确认：小程序内部使用，该需求作废）。
    // 关联表 biz_customer_file 由 V2026.09.13.5 迁移删除。

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/list")
    public Result<IPage<CustomerResponse>> page(
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "15") int size,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String industry,
            @RequestParam(required = false) Long officeId,
            @RequestParam(required = false) Long regionId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long ownerId,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String devType,
            @RequestParam(required = false) String groupName,
            @RequestParam(required = false) Long deptId,
            @RequestParam(required = false) String protectionStatus,
            @RequestParam(required = false) String province,
            @RequestParam(required = false) String city,
            // ---- 【容量加固·服务端分页 2026-10-05】高级筛选全部提升为服务端参数 ----
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate regDateStart,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate regDateEnd,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate expDateStart,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate expDateEnd,
            @RequestParam(required = false) String userIds,
            @RequestParam(required = false) String officeIds,
            @RequestParam(required = false) String ownerName) {
        return Result.ok(customerFacade.page(buildListFilter(new CustomerListQuery(keyword, industry, officeId, regionId, status,
                ownerId, scope, devType, groupName, deptId, protectionStatus, province, city,
                regDateStart, regDateEnd, expDateStart, expDateEnd, userIds, officeIds, ownerName)), current, size));
    }

    /**
     * 【容量加固·服务端分页 2026-10-05】类型页签计数:与 /list 同参数(无分页),
     * 返回五个开发类型页签(含"全部")在当前筛选下的计数,供前端页签角标。
     */
    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/list/counts-by-filter")
    public Result<Map<String, Long>> countsByFilter(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String industry,
            @RequestParam(required = false) Long officeId,
            @RequestParam(required = false) Long regionId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Long ownerId,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String groupName,
            @RequestParam(required = false) Long deptId,
            @RequestParam(required = false) String protectionStatus,
            @RequestParam(required = false) String province,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate regDateStart,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate regDateEnd,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate expDateStart,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate expDateEnd,
            @RequestParam(required = false) String userIds,
            @RequestParam(required = false) String officeIds,
            @RequestParam(required = false) String ownerName) {
        return Result.ok(customerService.countByDevType(buildListFilter(new CustomerListQuery(keyword, industry, officeId, regionId, status,
                ownerId, scope, null, groupName, deptId, protectionStatus, province, city,
                regDateStart, regDateEnd, expDateStart, expDateEnd, userIds, officeIds, ownerName))));
    }

    /** /list 与 /list/counts-by-filter 共用的条件组装(含 csv 长整型解析) */
    private record CustomerListQuery(String keyword, String industry, Long officeId, Long regionId,
                                     String status, Long ownerId, String scope, String devType,
                                     String groupName, Long deptId, String protectionStatus,
                                     String province, String city,
                                     java.time.LocalDate rs, java.time.LocalDate re,
                                     java.time.LocalDate es, java.time.LocalDate ee,
                                     String userIds, String officeIds, String ownerName) {}

    private CustomerListFilter buildListFilter(CustomerListQuery q) {
        return new CustomerListFilter(q.keyword(), q.industry(), q.officeId(), q.regionId(), q.deptId(),
                q.status(), q.ownerId(), q.scope(), q.devType(), q.groupName(), q.protectionStatus(),
                q.province(), q.city(), q.rs(), q.re(), q.es(), q.ee(),
                parseLongCsv(q.userIds()), parseLongCsv(q.officeIds()), q.ownerName());
    }

    /** 【L3 2026-10-08】userIds/officeIds CSV 数量上限:防构造巨型 IN 列表放大查询;
     *  常规筛选远用不到 200 个,超限截断取前 200(静默截断,与 csv 参数既有宽松容错风格一致)。 */
    private static final int CSV_ID_LIMIT = 200;

    static List<Long> parseLongCsv(String csv) { // 包可见:供同包单测直接断言去重/上限(L3)
        if (csv == null || csv.isBlank()) return java.util.List.of();
        List<Long> ids = new java.util.ArrayList<>();
        for (String part : csv.split(",")) {
            String t = part.trim();
            if (t.isEmpty()) continue;
            try {
                ids.add(Long.parseLong(t));
            } catch (NumberFormatException ignored) {
                // 容错:脏值跳过(与既有 csv 参数宽松风格一致)
            }
        }
        if (ids.isEmpty()) return java.util.List.of();
        // 【L3 2026-10-08】去重(officeIds 下游 in 条件此前不去重,userIds 下游原有 distinct 统一前置)
        // + 上限 200 截断(巨型 IN 放大向量护栏)
        return ids.stream().distinct().limit(CSV_ID_LIMIT).toList();
    }

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/list/counts")
    public Result<Map<String, Long>> listCounts() {
        return Result.ok(customerService.listScopeCounts());
    }

    /**
     * 新增/编辑客户表单「所属集团」下拉候选（历史集团名去重，范围同客户列表）
     * 【2026-09-13】此前该字段是纯自由文本，同一集团易出现多种写法；改为可选可新建下拉。
     * 注：不使用 sys_group —— 那是「集团/法人租户配置」（权限体系顶层单元），与本字段语义不同。
     */
    @PreAuthorize("hasAuthority('customer:add') or hasAuthority('customer:edit')")
    @GetMapping("/group-names")
    public Result<List<String>> groupNames() {
        return Result.ok(customerService.listGroupNames());
    }

    // 【P0-2 2026-11-12 外部审计 HIGH 退役】GET /api/customer/rankings 已删除——双端零引用的
    // 休眠端点, 三段原生 SQL 仅集团过滤、无数据范围/分享制收口(销售员可读全集团客户聚合),
    // 属越权面; 现行排行入口=GET /api/statistics/customer-rankings(applyDataScope 收口, 前端在用)。

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/{id}")
    public Result<CustomerResponse> getById(@PathVariable Long id) {
        accessService.assertCanView(id);
        return Result.ok(customerFacade.getById(id));
    }

    @PreAuthorize("hasAuthority('customer:add')")
    @PostMapping("/add")
    public Result<Long> create(@RequestBody CustomerRequest customer) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺名直达 DB NOT NULL 报 500，前置 400——这一道校验在门面里，位置不变（进服务之前）
        return Result.ok(customerFacade.create(customer));
    }

    @PreAuthorize("hasAuthority('customer:edit')")
    @PutMapping("/{id}")
    public Result<Void> update(@PathVariable Long id, @RequestBody CustomerRequest customer) {
        accessService.assertCanEdit(id);
        customerFacade.update(id, customer);
        return Result.ok();
    }

    // ====== 【PR-05 2026-09-19】客户+指标同事务组合提交 ======
    // 两步保存的部分成功问题(建客户成功、存指标失败→界面报"保存失败"但客户已入库,
    // 重试重复建客)由组合端点根治;旧的两步端点保留兼容。

    /** 组合提交请求体 {@link CustomerWithIndicatorRequest}: customer 必填, indicator 可空(空=只存客户,与表单 shouldSaveIndicator 口径一致) */
    @PreAuthorize("hasAuthority('customer:add')")
    @PostMapping("/full")
    public Result<Long> createFull(@RequestBody CustomerWithIndicatorRequest body,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            jakarta.servlet.http.HttpServletResponse response) {
        if (body.getCustomer() == null) {
            throw new BusinessException(400, "缺少客户信息");
        }
        // 指标写入沿用独立指标端点的 customer:edit 语义——组合端点不放宽权限
        if (body.getIndicator() != null && !SecurityUtils.hasAuthority("customer:edit")) {
            throw new BusinessException(403, "保存客情指标需要客户编辑权限");
        }
        // 【PR-05 残余 2026-09-21】强幂等:客户端随机 Idempotency-Key + Redis PENDING/RESULT。
        // 重试/双击拿到同一个客户 id(响应头 Idempotent-Replay: true),不再重复建客;
        // Redis 异常按"无幂等"放行,不阻断业务(与安全审计同口径的旁路降级)。
        IdemState idem = beginIdempotency(idempotencyKey, response);
        if (idem.replayId() != null) return Result.ok(idem.replayId());
        try {
            Long id = customerFacade.createWithIndicator(body.getCustomer(), body.getIndicator());
            if (idem.scoped() != null && idem.owner()) {
                idempotencyService.finish(idem.scoped(), String.valueOf(id));
            }
            return Result.ok(id);
        } catch (RuntimeException e) {
            if (idem.scoped() != null && idem.owner()) {
                idempotencyService.abort(idem.scoped());   // 失败释放,允许立即重试
            }
            throw e;
        }
    }

    private record IdemState(String scoped, boolean owner, Long replayId) {}

    /** 幂等键预处理：回放历史结果或抢占执行权（S3776 拆分，语义与原内联逻辑一致）。 */
    private IdemState beginIdempotency(String idempotencyKey, HttpServletResponse response) {
        if (!idempotencyService.isValidKey(idempotencyKey)) return new IdemState(null, false, null);
        String scoped = idempotencyService.scope("customer:full", SecurityUtils.getCurrentUserId(), idempotencyKey);
        String prior = idempotencyService.awaitResult(scoped, 0);
        if (prior != null) {
            response.setHeader("Idempotent-Replay", "true");
            return new IdemState(scoped, false, Long.valueOf(prior));
        }
        boolean owner = idempotencyService.tryBegin(scoped);
        if (!owner) {
            // 同键请求正在执行:短等其结果(最多 5s),等不到则放行(幂等降级)
            String waited = idempotencyService.awaitResult(scoped, 5000);
            if (waited != null) {
                response.setHeader("Idempotent-Replay", "true");
                return new IdemState(scoped, false, Long.valueOf(waited));
            }
        }
        return new IdemState(scoped, owner, null);
    }

    @PreAuthorize("hasAuthority('customer:edit')")
    @PutMapping("/{id}/full")
    public Result<Void> updateFull(@PathVariable Long id, @RequestBody CustomerWithIndicatorRequest body) {
        if (body.getCustomer() == null) {
            throw new BusinessException(400, "缺少客户信息");
        }
        accessService.assertCanEdit(id);
        customerFacade.updateWithIndicator(id, body.getCustomer(), body.getIndicator());
        return Result.ok();
    }

    /** 【议题五.4 裁决】归档(默认隐藏,可筛含归档) */
    @PreAuthorize("hasAuthority('customer:edit')")
    @PostMapping("/{id}/archive")
    public Result<Void> archive(@PathVariable Long id) {
        customerService.archive(id);
        return Result.ok();
    }

    /** 【议题五.4】从归档恢复 */
    @PreAuthorize("hasAuthority('customer:edit')")
    @PostMapping("/{id}/restore")
    public Result<Void> restore(@PathVariable Long id) {
        customerService.restore(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('customer:delete')")
    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        accessService.assertCanDelete(id);
        customerService.delete(id);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/{id}/logs")
    public Result<List<CustomerLogResponse>> getLogs(@PathVariable Long id) {
        accessService.assertCanView(id);
        return Result.ok(customerFacade.getLogs(id));
    }

    /** 【生命线 2026-11-02 裁决D】客户完整生命线: 建档/开票推进/人工维护开票日/延期/释放/捞取/转移,
     *  时间倒序; 可见性与详情同口径(customer:view + assertCanView 数据范围)。 */
    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/{id}/events")
    public Result<List<CustomerEventResponse>> getEvents(@PathVariable Long id) {
        accessService.assertCanView(id);
        return Result.ok(customerFacade.getEvents(id));
    }

    @PreAuthorize("hasAuthority('customer:edit')")
    @PostMapping("/{id}/logs")
    public Result<Void> addLog(@PathVariable Long id, @RequestBody CustomerLogWithTaskRequest log) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺 content 直达 DB NOT NULL 报 500，前置 400
        if (log == null || log.getContent() == null || log.getContent().isBlank()) {
            throw new BusinessException(400, "跟进内容不能为空");
        }
        accessService.assertCanEdit(id);
        if (log.getTask() != null) {
            // 【CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036】带了任务：还要「任务管理」码（和 POST /api/task 认的一样）。
            // 没有就在入口挡住、日志也不落——不再出现「日志记了、任务没建成」；有了就交给门面在同一事务里落日志 + 任务
            if (!SecurityUtils.hasAuthority(LIT_TASK_MANAGE)) {
                throw new BusinessException(403, "跟进记录带任务需要「任务管理」权限");
            }
            customerFacade.addLogWithTask(id, log);
            return Result.ok();
        }
        customerFacade.addLog(id, log);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/statistics")
    public Result<Map<String, Object>> statistics() {
        return Result.ok(customerService.getStatistics());
    }


    // ====== 开票记录 ======

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/{id}/invoices")
    public Result<List<InvoiceResponse>> getInvoices(@PathVariable Long id) {
        accessService.assertCanView(id);
        if (!SecurityUtils.hasAuthority(LIT_FINANCE_VIEW)) return Result.ok(List.of());
        return Result.ok(customerFacade.getInvoices(id));
    }

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/{id}/invoices/summary")
    public Result<Map<String, Object>> getInvoiceSummary(@PathVariable Long id) {
        accessService.assertCanView(id);
        if (!SecurityUtils.hasAuthority(LIT_FINANCE_VIEW)) return Result.ok(Map.of("totalCount", 0, "totalAmount", 0));
        return Result.ok(customerService.getInvoiceSummary(id));
    }

    // 【死码清理 2026-11-08】逐笔开票/回款 8 个写端点已删(POST /{id}/invoices、/{id}/invoices/{iid}/confirm、
    // /{id}/invoices/{iid}/void、DELETE /{id}/invoices/{iid}、POST /{id}/payments、/{id}/payments/{pid}/confirm、
    // /{id}/payments/{pid}/void、DELETE /{id}/payments/{pid})：2026-10-10 改阶段总额录入制后 UI 入口双端退役
    // (PC FinanceTab 只读历史+阶段表单; MP 无调用页)，11-08 审计实拉零调用。阶段总额写端点
    // POST /{id}/stage-amounts 为活码保留(三通道 @PreAuthorize + assertCanManageFinance)。
    // Service 层方法与行为测试暂留(历史台账只读口径与审计留痕逻辑仍被测试钉住)。

    // ====== 阶段开票回款(2026-10-10 半年/全年总额录入制, 逐笔录入入口同批下线改只读历史) ======

    /** 阶段列表+判定摘要; 无 finance:view 只见空骨架(与 invoices 口径一致, 财务数据不外露) */
    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/{id}/stage-amounts")
    public Result<Map<String, Object>> getStageAmounts(@PathVariable Long id) {
        accessService.assertCanView(id);
        if (!SecurityUtils.hasAuthority(LIT_FINANCE_VIEW)) {
            return Result.ok(Map.of("rows", List.of(), "coreType", "", "baseYear", 0,
                    "annualInvoiceAmount", 0, "annualPaymentAmount", 0));
        }
        return Result.ok(customerService.getStageAmountSummary(id));
    }

    // 【2026-11-03 拆码】新增第三通道 customer:finance:edit(开票回款编辑, 带自己的数据范围)
    // 【PERM-CODE-TIER-DELTA-20261215 方案甲】finance:manage(持码不看范围)退役, 通道从三支减为两支:
    // 「开票回款编辑」+ 它的档位, 或 (customer:edit ∧ finance:view ∧ 编辑范围)。
    @PreAuthorize("hasAuthority('customer:finance:edit') or (hasAuthority('customer:edit') and hasAuthority('finance:view'))")
    @PostMapping("/{id}/stage-amounts")
    public Result<Void> saveStageAmount(@PathVariable Long id,
                                        @RequestBody com.aigicrm.module.customer.dto.StageAmountRequest req) {
        // 【E1 2026-10-21 产品拍板"放开"】阶段总额保存与发票/回款端点统一对象校验:
        // assertCanManageFinance(开票回款编辑 + 范围; 未持者维持 assertCanEdit 口径)。原 assertCanEdit
        // 使"仅持财务编辑码"的用户在 @PreAuthorize 放行后仍被拒(BusinessException 400), 与 finance.md §2
        // "两类持有者都可操作"的承诺矛盾(2026-10-12 已登记缺口, 详见该文档闭环记录)。
        accessService.assertCanManageFinance(id);
        customerService.saveStageAmount(id, req);
        return Result.ok();
    }

    // ====== 客户指标 ======

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/{id}/indicator")
    public Result<CustomerIndicatorResponse> getIndicator(@PathVariable Long id) {
        accessService.assertCanView(id);
        return Result.ok(customerFacade.getIndicator(id));
    }

    @PreAuthorize("hasAuthority('customer:edit')")
    @PostMapping("/{id}/indicator")
    public Result<Void> saveIndicator(@PathVariable Long id, @RequestBody CustomerIndicatorRequest data) {
        accessService.assertCanEdit(id);
        customerFacade.saveIndicator(id, data);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('customer:edit')")
    @PutMapping("/{id}/relationship")
    public Result<Void> saveRelationship(@PathVariable Long id, @RequestBody Map<String, Integer> body) {
        accessService.assertCanEdit(id);
        customerService.saveRelationshipScore(id, body.getOrDefault("score", 0));
        return Result.ok();
    }

    // ====== 客户分享 ======

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/{id}/shares")
    public Result<List<CustomerShareResponse>> getShares(@PathVariable Long id) {
        accessService.assertCanView(id);
        return Result.ok(customerFacade.getShares(id));
    }

    @PreAuthorize("hasAuthority('customer:edit')")
    @PostMapping("/{id}/shares")
    public Result<Void> addShares(@PathVariable Long id, @RequestBody Map<String, List<Long>> body) {
        accessService.assertCanEdit(id);
        customerService.addShares(id, body.getOrDefault("userIds", List.of()));
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('customer:edit')")
    @DeleteMapping("/{id}/shares/{userId}")
    public Result<Void> removeShare(@PathVariable Long id, @PathVariable Long userId) {
        accessService.assertCanEdit(id);
        customerService.removeShare(id, userId);
        return Result.ok();
    }

    /**
     * 手动释放客户到公海池
     */
    @PreAuthorize("hasAuthority('customer:edit')")
    @PostMapping("/{id}/release")
    public Result<Void> release(@PathVariable Long id, @RequestBody Map<String, String> body) {
        accessService.assertCanEdit(id);
        CustomerResponse customer = customerFacade.getById(id);
        // 【2026-08-14 404 防探测】与 assertCanEdit/Service.getById 统一文案, 消除存在性 oracle
        if (customer == null) throw new BusinessException(404, "客户不存在或无权访问");
        // 只有客户负责人才能释放
        Long currentUserId = SecurityUtils.getCurrentUserId();
        String dataScope = SecurityUtils.getCurrentDataScope();
        if (!"all".equals(dataScope) && !currentUserId.equals(customer.getOwnerId())) {
            throw new BusinessException("只有客户负责人才能释放客户");
        }
        // 【SEA-ARCHIVED-REFUSE-DELTA-20261216 · DEC-AIGICRM-030】归档客户不入公海：直接调接口也回一句说清楚的话。
        // 放在找池之前——拒绝只能是因为归档，不会被「办事处没配池」抢先。服务层 addToSea 那道照旧留着（别的入口靠它）
        if ("archived".equals(customer.getStatus())) {
            throw new BusinessException("归档客户不入公海，请先恢复");
        }
        // 客户所属办事处必须能匹配到公海池,否则阻止释放
        if (seaService.matchSeaConfig(customer.getOfficeId()) == null) {
            throw new BusinessException("该客户所属办事处未配置公海池，无法释放");
        }
        // 【体检 P1 2026-10-12】在途审批守卫: 有延期/转移审批在途时释放, 审批通过会把池内客户
        // 拉回私海/盲改属主(双归属); 与删除口的 assertDeletable 同判据
        customerService.assertNoActiveApprovals(id);
        String reason = body.getOrDefault("reason", "放弃客户");
        seaService.addToSea(id, reason);
        // 释放后删除该客户的所有分享
        customerService.removeAllShares(id);
        return Result.ok();
    }

    /**
     * 简易用户列表（用于分享选人，不需要system:user:view权限）
     *
     * @deprecated 【PERSON-PICKER-DELTA-20261208】选人的统一入口是 {@code GET /api/common/picker/users}
     *             （登录即可、带搜索、去掉服务账号）。这是旧入口：PC 与小程序现有的调用方换到统一入口之前
     *             继续保留、行为不变；全部换完后删除，新代码不要再调它。
     */
    @Deprecated
    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/users/simple")
    public Result<List<Map<String, Object>>> simpleUserList() {
        return Result.ok(customerService.getSimpleUserList());
    }

    // ====== 联系人 ======

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/{id}/contacts")
    public Result<List<ContactResponse>> getContacts(@PathVariable Long id) {
        accessService.assertCanView(id);
        if (!SecurityUtils.hasAuthority("contact:view")) return Result.ok(List.of());
        return Result.ok(customerFacade.getContacts(id));
    }

    // 【死码清理 2026-11-08】摘除 contact:manage OR 支路(前后端零消费, 11-08 实拉确证; 随
    // V2026.11.08.1 删 sys_menu 登记行)——联系人写操作统一 customer:edit 单码
    @PreAuthorize("hasAuthority('customer:edit')")
    @PostMapping("/{id}/contacts")
    public Result<Void> addContact(@PathVariable Long id, @RequestBody ContactRequest contact) {
        accessService.assertCanEdit(id);
        customerFacade.addContact(id, contact);
        return Result.ok();
    }

    // 【死码清理 2026-11-08】同 addContact: contact:manage OR 支路摘除
    @PreAuthorize("hasAuthority('customer:edit')")
    @PutMapping("/{id}/contacts/{contactId}")
    public Result<Void> updateContact(@PathVariable Long id, @PathVariable Long contactId,
                                       @RequestBody ContactRequest contact) {
        accessService.assertCanEdit(id);
        customerFacade.updateContact(id, contactId, contact);
        return Result.ok();
    }

    // 【死码清理 2026-11-08】同 addContact: contact:manage OR 支路摘除
    @PreAuthorize("hasAuthority('customer:edit')")
    @DeleteMapping("/{id}/contacts/{contactId}")
    public Result<Void> deleteContact(@PathVariable Long id, @PathVariable Long contactId) {
        accessService.assertCanEdit(id);
        customerService.deleteContact(id, contactId);
        return Result.ok();
    }

    // ====== 回款记录 ======

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/{id}/payments")
    public Result<List<PaymentResponse>> getPayments(@PathVariable Long id) {
        accessService.assertCanView(id);
        if (!SecurityUtils.hasAuthority(LIT_FINANCE_VIEW)) return Result.ok(List.of());
        return Result.ok(customerFacade.getPayments(id));
    }

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/{id}/payments/summary")
    public Result<Map<String, Object>> getPaymentSummary(@PathVariable Long id) {
        accessService.assertCanView(id);
        if (!SecurityUtils.hasAuthority(LIT_FINANCE_VIEW)) return Result.ok(Map.of("totalCount", 0, "totalAmount", 0));
        return Result.ok(customerService.getPaymentSummary(id));
    }

    // 【死码清理 2026-11-08】POST /{id}/payments 与 DELETE /{id}/payments/{paymentId} 随逐笔回款
    // 写端点批删除(见上方开票区注记); 只读 /payments、/payments/summary 保留。

    // ====== 批量导入 ======

    @PreAuthorize("hasAuthority('customer:import')")
    @PostMapping("/import")
    public Result<CustomerImportResult> importCustomers(@RequestParam("file") MultipartFile file) {
        // 【六层验收 2026-11-08】空body 500 修复：非 multipart/缺 file part 由 GlobalExceptionHandler
        // 统一回 400(MultipartException/MissingServletRequestPartException)；空文件仍由下方 ImportGuard 拦截
        // 【BS-D 2026-09-19】导入资源上限统一收口(非空/扩展名/大小 5MB)
        com.aigicrm.common.util.ImportGuard.checkFile(file);
        return Result.ok(customerService.importCustomers(file));
    }

    @PreAuthorize("hasAuthority('customer:import')")
    @GetMapping("/import/template")
    public void downloadTemplate(HttpServletResponse response) throws java.io.IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment;filename=" +
                URLEncoder.encode("客户导入模板.xlsx", StandardCharsets.UTF_8));
        writeTemplateWorkbook(response.getOutputStream());
    }

    /** 【导入模板=导出五页签一致 2026-12-01 用户拍板】镜像导出工作簿结构：
     *  0=客户列表(=导入主表, 28 列=CustomerImportDTO, 含示例行)；
     *  1-4=联系人/开票记录/回款记录/阶段金额明细页签(列头=导出同一 Row 模型, 空表——
     *  导入解析只读第 0 页签(CustomerWriteService 按 index), 明细批量导入为独立需求未立项)；
     *  5=填写说明。 */
    void writeTemplateWorkbook(java.io.OutputStream out) {

        // 示意数据行（【客户导入对齐 2026-12-01】模板=导出主表 28 列字面一致(Q1=C):
        // 系统列留空不示例; 负责人示例按姓名指定(Q2=B)）
        CustomerImportDTO sample = new CustomerImportDTO();
        sample.setCustomerName("示例：山西XX钢铁有限公司");
        sample.setAlias("示例别名：晋钢");
        sample.setInvoiceName("山西XX钢铁有限公司");
        sample.setIndustry("冶金");
        sample.setDevType("突破开拓");
        sample.setGroupName("XX钢铁集团");
        sample.setBranchCompany("XX分公司");
        sample.setUnitName("XX厂矿");
        sample.setCapacity("500万吨/年");
        sample.setProvince("山西省");
        sample.setCity("太原市");
        sample.setDistrict("清徐县");
        sample.setAddress("XX工业园区XX路XX号");
        sample.setHasTerminal(1);
        sample.setRegisterDate(java.time.LocalDate.of(2026, 1, 15));
        sample.setOwnerName("张三");
        sample.setRemark("此为示意数据，导入时请删除此行");

        // 填写说明数据（3列：字段/类型/填写说明；行序=模板列序=导出主表列序）
        List<List<String>> refData = new java.util.ArrayList<>();
        refData.add(List.of("编号", "系统自动", "客户编号由系统自动生成，请留空勿填"));
        refData.add(List.of("客户名称", "必填", "订货客户的全称，如'山西XX钢铁有限公司'"));
        refData.add(List.of("别名", "选填", "客户简称/别名，可留空"));
        refData.add(List.of("开票名称", "选填", "发票抬头，与客户名称相同可留空"));
        refData.add(List.of("行业", "必填", "可选: 冶金/煤矿/化工/电力/有色金属/机械/工程公司/维修厂/其他终端客户"));
        refData.add(List.of("开发类型", "必填", "可选: 成熟创新/突破开拓/铺垫宣传"));
        refData.add(List.of("所属集团", "选填", "集团公司名称，如'XX钢铁集团'"));
        refData.add(List.of("所属分公司", "选填", "分公司名称"));
        refData.add(List.of("所属单位", "选填", "厂矿单位名称"));
        refData.add(List.of("产能", "选填", "如'500万吨/年'"));
        refData.add(List.of("省", "选填", "如'山西省'"));
        refData.add(List.of("市", "选填", "如'太原市'"));
        refData.add(List.of("县", "选填", "如'清徐县'"));
        refData.add(List.of("厂址", "选填", "详细地址"));
        refData.add(List.of("终端", "选填", "1=是 0=否"));
        refData.add(List.of("注册日", "选填", "日期格式: 2026-01-15；未填按导入当天兜底计算保护期，导入结果会提示"));
        refData.add(List.of("最近开票日期", "系统自动", "由发票记录自动推导，请留空勿填（填写也会被系统清空）"));
        refData.add(List.of("到期日", "系统自动", "按保护期规则自动计算，请留空勿填"));
        refData.add(List.of("捞取到期日", "系统自动", "由公海捞取自动计算，请留空勿填"));
        refData.add(List.of("转移日", "系统自动", "由转移事件自动记录，请留空勿填"));
        refData.add(List.of("捞取日期", "系统自动", "由公海捞取自动记录，请留空勿填"));
        refData.add(List.of("备注", "选填", "任何补充信息，导入时删除示例行"));
        refData.add(List.of("状态", "系统自动", "新建客户自动为正常状态，请留空勿填"));
        refData.add(List.of("保护状态", "系统自动", "按保护期规则自动计算，请留空勿填"));
        refData.add(List.of("负责人", "选填", "按姓名指定负责人：须为在职且唯一、有客户查看权限的姓名；留空=导入人本人；查无/重名/无权限 → 该行失败并提示"));
        refData.add(List.of("管理上级", "系统自动", "由人员组织关系决定，请留空勿填"));
        refData.add(List.of("办事处", "系统自动", "默认=导入人所在办事处，请留空勿填"));
        refData.add(List.of("大区", "系统自动", "由办事处归属自动决定，请留空勿填"));

        // 填写说明表头
        List<List<String>> refHeaders = new java.util.ArrayList<>();
        refHeaders.add(List.of("字段"));
        refHeaders.add(List.of("类型"));
        refHeaders.add(List.of("填写说明"));

        // 【五页签一致】无模型 writer + 每页签 head 类(与 CustomerExportWorkbook 同款写法):
        // 0=客户列表(导入主表) 1-4=明细空表(列头=导出同一 Row 模型) 5=填写说明
        cn.idev.excel.ExcelWriter writer = FastExcel.write(out).build();
        writer.write(List.of(sample), FastExcel.writerSheet(0, "客户列表").head(CustomerImportDTO.class).build());
        writer.write(java.util.Collections.emptyList(), FastExcel.writerSheet(1, "联系人")
                .head(com.aigicrm.module.customer.dto.CustomerContactExportRow.class).build());
        writer.write(java.util.Collections.emptyList(), FastExcel.writerSheet(2, "开票记录")
                .head(com.aigicrm.module.customer.dto.CustomerInvoiceExportRow.class).build());
        writer.write(java.util.Collections.emptyList(), FastExcel.writerSheet(3, "回款记录")
                .head(com.aigicrm.module.customer.dto.CustomerPaymentExportRow.class).build());
        writer.write(java.util.Collections.emptyList(), FastExcel.writerSheet(4, "阶段金额")
                .head(com.aigicrm.module.customer.dto.CustomerStageAmountExportRow.class).build());
        writer.write(refData, FastExcel.writerSheet(5, "填写说明").head(refHeaders).build());
        writer.finish();
    }

    @PreAuthorize("hasAuthority('customer:export')")
    @GetMapping("/export")
    public void export(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String industry,
            @RequestParam(required = false) Long officeId,
            @RequestParam(required = false) Long regionId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String scope,
            @RequestParam(required = false) String devType,
            @RequestParam(required = false) Long deptId,
            @RequestParam(required = false) String protectionStatus,
            @RequestParam(required = false) String province,
            @RequestParam(required = false) String city,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate regDateStart,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate regDateEnd,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate expDateStart,
            @RequestParam(required = false) @org.springframework.format.annotation.DateTimeFormat(iso = org.springframework.format.annotation.DateTimeFormat.ISO.DATE) java.time.LocalDate expDateEnd,
            @RequestParam(required = false) String userIds,
            @RequestParam(required = false) String officeIds,
            @RequestParam(required = false) String ownerName,
            HttpServletResponse response) throws java.io.IOException {
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment;filename=" +
                URLEncoder.encode("客户列表.xlsx", StandardCharsets.UTF_8));
        // 【容量加固 2026-10-05】查全部（不分页），受数据范围控制——
        // 改走 exportList 做全量查询——旧实现只取第一页一万条, 会被分页拦截器的五百条上限静默截断；
        // 同时导出与列表共用同一套列表条件构造, 含高级筛选, 口径一致。
        // 【客户导出变更单 2026-12-01】多 sheet 打包(Q1): 主表 + 联系人/开票/回款/阶段金额, 按客户编号关联;
        // 权限(customer:export)与数据范围口径不变(Q2), 明细客户集合与主表严格一致; 文件名不变。
        // 【EXPORT-FIELD-SCOPE-DELTA-20261208】明细页签按字段码裁剪: 有 contact:view 才带联系人,
        // 有 finance:view 才带开票/回款/阶段金额——与详情页同口径(缺码时页面返回空, 此前导出却全有);
        // 缺码的明细不查库、不生成页签。权限齐全的账号, 文件与此前逐页签一致。
        // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】查行、按字段码裁明细、主表状态列经字典转中文、写工作簿这几步都在门面里做，
        // 先后没变；回给这里的是主表行数和明细，留痕要用
        CustomerFacade.Exported exported = customerFacade.export(buildListFilter(new CustomerListQuery(keyword, industry, officeId,
                regionId, status, null, scope, devType, null, deptId, protectionStatus, province, city,
                regDateStart, regDateEnd, expDateStart, expDateEnd, userIds, officeIds, ownerName)), response.getOutputStream());
        // 【EXPORT-FIELD-SCOPE-DELTA-20261208】导出留痕: 导出是查询请求, LogAspect 不记, 文件写出成功后补一条
        // (筛选项只记名字、不记值)
        ExportAuditService.RowCounts counts = new ExportAuditService.RowCounts().add("客户列表", exported.customers());
        ExportAuditService.addDetailSheetCounts(counts, exported.detail());
        exportAuditService.recordExport(ExportAuditService.MODULE_CUSTOMER, "客户导出",
                ExportAuditService.queryParameterNames(), counts,
                ExportAuditService.trimmedNote(exported.detail().excludedSheets()));
    }

    @PreAuthorize("hasAuthority('customer:view')")
    @GetMapping("/check-name")
    public Result<java.util.Map<String, Object>> checkName(@RequestParam String name,
            @RequestParam(required = false) Long excludeId) {
        // 【工作流复核确认修复】excludeId: 编辑已有客户时排除自身——原名失焦查重命中自己,
        // 弹"此客户已由你创建请更换名称"误导用户
        boolean exists = customerService.existsByName(name, excludeId);
        java.util.Map<String, Object> result = new java.util.HashMap<>();
        result.put("exists", exists);
        if (exists) {
            customerService.getDuplicateInfo(name).ifPresent(info -> {
                result.put("createdBy", info.getOrDefault("createdBy", ""));
                result.put(LIT_CREATEDAT, info.getOrDefault(LIT_CREATEDAT, ""));
            });
        }
        return Result.ok(result);
    }
}
