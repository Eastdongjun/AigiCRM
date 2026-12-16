package com.aigicrm.module.customer.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.customer.dto.ContactRequest;
import com.aigicrm.module.customer.dto.ContactResponse;
import com.aigicrm.module.customer.dto.CustomerEventResponse;
import com.aigicrm.module.customer.dto.CustomerExportDetailRows;
import com.aigicrm.module.customer.dto.CustomerIndicatorRequest;
import com.aigicrm.module.customer.dto.CustomerIndicatorResponse;
import com.aigicrm.module.customer.dto.CustomerLogRequest;
import com.aigicrm.module.customer.dto.CustomerLogResponse;
import com.aigicrm.module.customer.dto.CustomerLogTaskRequest;
import com.aigicrm.module.customer.dto.CustomerLogWithTaskRequest;
import com.aigicrm.module.customer.dto.CustomerRequest;
import com.aigicrm.module.customer.dto.CustomerResponse;
import com.aigicrm.module.customer.dto.CustomerShareResponse;
import com.aigicrm.module.customer.dto.InvoiceResponse;
import com.aigicrm.module.customer.dto.PaymentResponse;
import com.aigicrm.module.customer.entity.BizContact;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.entity.BizCustomerEvent;
import com.aigicrm.module.customer.entity.BizCustomerIndicator;
import com.aigicrm.module.customer.entity.BizCustomerLog;
import com.aigicrm.module.customer.entity.BizCustomerShare;
import com.aigicrm.module.customer.entity.BizInvoice;
import com.aigicrm.module.customer.entity.BizPayment;
import com.aigicrm.module.task.entity.BizTask;
import com.aigicrm.module.task.service.TaskService;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.OutputStream;
import java.util.List;
import java.util.Objects;

/**
 * 客户控制器的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。控制器碰实体的几处在这里换成 Request / Response：
 * 列表（分页对象原地换记录）、详情、新建 / 编辑（含「客户 + 客情指标」组合提交）的入参，
 * 跟进日志、生命线、客情指标、分享、联系人、开票记录、回款记录的出参和入参，还有导出
 * （查行 → 明细按字段码裁剪 → 主表状态列经字典转中文 → 写工作簿，四步的先后不变）。
 * 原来控制器里落在新建客户上的那一道「客户名称不能为空」逐字搬到这里。
 * 访问校验、归属判定、权限码、幂等、导出留痕都还在控制器里，一行没动。原来的几个服务不动；
 * 本来就不碰实体的接口（页签计数、统计、阶段总额、分享的增删、查重、导入和模板）照旧直接问服务。
 *
 * @see CustomerService 它自己也收着一层业务，名字相近但不是一回事：这个类只管「接口上的对象」和「实体」之间怎么换
 *      （唯一的例外是 {@link #addLogWithTask}：日志 + 任务同一事务的编排，DEC-AIGICRM-036）
 */
@Service
@RequiredArgsConstructor
public class CustomerFacade {

    private final CustomerService customerService;
    private final CustomerEventService customerEventService;
    private final CustomerDetailExportService customerDetailExportService;
    /** 只给「写日志同时建任务」那一个方法用（DEC-AIGICRM-036） */
    private final TaskService taskService;

    /** 列表那一页：就在服务给的分页对象上把记录换掉（MyBatis-Plus 自带的 convert），分页对象本身原样发出去 */
    public IPage<CustomerResponse> page(CustomerListFilter filter, int current, int size) {
        IPage<BizCustomer> page = customerService.pageList(filter, current, size);
        return page == null ? null : page.convert(CustomerFacade::toCustomerResponse);
    }

    /** 一条客户（转成出参）；客户不存在时是 null。详情、释放都用它 */
    public CustomerResponse getById(Long id) {
        return toCustomerResponse(customerService.getById(id));
    }

    /** 新建客户：落库后的编号在这里回给控制器（服务把它填在实体上） */
    public Long create(CustomerRequest customer) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺名直达 DB NOT NULL 报 500，前置 400
        if (customer == null || customer.getCustomerName() == null || customer.getCustomerName().isBlank()) {
            throw new BusinessException(400, "客户名称不能为空");
        }
        BizCustomer entity = toCustomerEntity(customer);
        customerService.create(entity);
        return entity.getId();
    }

    /** 编号取路径上的那一个，其余取请求体的 */
    public void update(Long id, CustomerRequest customer) {
        BizCustomer entity = Objects.requireNonNull(toCustomerEntity(customer));
        entity.setId(id);
        customerService.update(entity);
    }

    /** 组合提交（新建）：客户必填、指标可空（空 = 只存客户），两段各自转成实体交给服务 */
    public Long createWithIndicator(CustomerRequest customer, CustomerIndicatorRequest indicator) {
        return customerService.createWithIndicator(toCustomerEntity(customer), toIndicatorEntity(indicator));
    }

    /** 组合提交（编辑）：编号怎么落由服务定，和原来控制器原样转交时一样 */
    public void updateWithIndicator(Long id, CustomerRequest customer, CustomerIndicatorRequest indicator) {
        customerService.updateWithIndicator(id, toCustomerEntity(customer), toIndicatorEntity(indicator));
    }

    public List<CustomerLogResponse> getLogs(Long id) {
        return toLogResponses(customerService.getLogs(id));
    }

    /** 客户生命线 */
    public List<CustomerEventResponse> getEvents(Long id) {
        return toEventResponses(customerEventService.listByCustomer(id));
    }

    /** 编号取路径上的那一个。「跟进内容不能为空」那一道校验在控制器里——它排在访问校验前面，先后不能变 */
    public void addLog(Long id, CustomerLogRequest log) {
        BizCustomerLog entity = Objects.requireNonNull(toLogEntity(log));
        entity.setCustomerId(id);
        customerService.addLog(entity);
    }

    /**
     * 【CUSTOMER-LOG-TASK-TX-DELTA-20261216 · DEC-AIGICRM-036】写一条跟进日志，同时按这条日志建「下一步任务」，同一事务：
     * 建任务那几道校验（标题、责任人、关联客户、计划时间不早于今天）任何一道不过，日志也一起回滚。
     *
     * <p>事务边界放在这里，由控制器经 Spring 代理调进来才生效（写在同类里自己调自己不算，{@code TaskService.create}
     * 的注释里记着这个坑）。这里也是本类唯一一处不只是「接口对象 ↔ 实体」转换的方法：它编排两个服务的写入。</p>
     *
     * @param id   客户编号（取路径上的）
     * @param log  日志那几项 + 任务那一段（{@code task} 不为空才进这里，「任务管理」码在控制器里判过了）
     */
    @Transactional
    public void addLogWithTask(Long id, CustomerLogWithTaskRequest log) {
        BizCustomerLog entity = Objects.requireNonNull(toLogEntity(log));
        entity.setCustomerId(id);
        customerService.addLog(entity);
        CustomerLogTaskRequest taskPart = log.getTask();
        BizTask task = new BizTask();
        task.setTitle(taskPart.getTitle());
        task.setDueDate(taskPart.getDueDate());
        // 责任人没传就是当前登录人（和电脑端原来建任务的做法一样）
        task.setAssigneeId(taskPart.getAssigneeId() != null ? taskPart.getAssigneeId() : SecurityUtils.getCurrentUserId());
        task.setCustomerId(id);
        task.setSourceLogId(entity.getId());
        taskService.create(task);
    }

    public List<InvoiceResponse> getInvoices(Long id) {
        return toInvoiceResponses(customerService.getInvoices(id));
    }

    public CustomerIndicatorResponse getIndicator(Long id) {
        return toIndicatorResponse(customerService.getIndicator(id));
    }

    public void saveIndicator(Long id, CustomerIndicatorRequest data) {
        customerService.saveIndicator(id, toIndicatorEntity(data));
    }

    public List<CustomerShareResponse> getShares(Long id) {
        return toShareResponses(customerService.getShares(id));
    }

    public List<ContactResponse> getContacts(Long id) {
        return toContactResponses(customerService.getContacts(id));
    }

    public void addContact(Long id, ContactRequest contact) {
        customerService.addContact(id, toContactEntity(contact));
    }

    public void updateContact(Long id, Long contactId, ContactRequest contact) {
        customerService.updateContact(id, contactId, toContactEntity(contact));
    }

    public List<PaymentResponse> getPayments(Long id) {
        return toPaymentResponses(customerService.getPayments(id));
    }

    /** 导出：查行 → 明细按字段码裁剪 → 主表状态列经字典转中文 → 写工作簿。回给控制器的是主表行数和明细，留痕要用 */
    public Exported export(CustomerListFilter filter, OutputStream out) {
        List<BizCustomer> rows = customerService.exportList(filter);
        boolean includeContacts = FieldPermissionService.canExportContacts();
        boolean includeFinance = FieldPermissionService.canExportFinance();
        CustomerExportDetailRows detail = customerDetailExportService.buildRows(rows, includeContacts, includeFinance);
        // 【客户导出中文化 2026-12-01】主表状态/保护状态列经数据字典转中文(改字典立即生效)
        customerDetailExportService.translateCustomers(rows);
        CustomerExportWorkbook.write(out, rows, detail);
        return new Exported(rows.size(), detail);
    }

    /** 导出写完之后回给控制器的两样：主表行数、明细（页签计数和「被裁掉的页签」都从它取） */
    public record Exported(int customers, CustomerExportDetailRows detail) {
    }

    /** 下面是转换，按类型各起名字。null 进 null 出；公开静态，登记簿上的钉直接调它们 */
    public static BizCustomer toCustomerEntity(CustomerRequest request) {
        if (request == null) {
            return null;
        }
        BizCustomer entity = new BizCustomer();
        entity.setId(request.getId());
        entity.setCustomerCode(request.getCustomerCode());
        entity.setCustomerName(request.getCustomerName());
        entity.setNameNorm(request.getNameNorm());
        entity.setDupExempt(request.getDupExempt());
        entity.setDeletedAt(request.getDeletedAt());
        entity.setDeletedBy(request.getDeletedBy());
        entity.setDeletedReason(request.getDeletedReason());
        entity.setDeleteSource(request.getDeleteSource());
        entity.setAlias(request.getAlias());
        entity.setInvoiceName(request.getInvoiceName());
        entity.setIndustry(request.getIndustry());
        entity.setDevType(request.getDevType());
        entity.setGroupName(request.getGroupName());
        entity.setGroupId(request.getGroupId());
        entity.setBranchCompany(request.getBranchCompany());
        entity.setLegalEntityId(request.getLegalEntityId());
        entity.setUnitName(request.getUnitName());
        entity.setCapacity(request.getCapacity());
        entity.setProvince(request.getProvince());
        entity.setCity(request.getCity());
        entity.setDistrict(request.getDistrict());
        entity.setAddress(request.getAddress());
        entity.setHasTerminal(request.getHasTerminal());
        entity.setRegisterDate(request.getRegisterDate());
        entity.setLastInvoiceDate(request.getLastInvoiceDate());
        entity.setExpireDate(request.getExpireDate());
        entity.setAdjustDate(request.getAdjustDate());
        entity.setTransferDate(request.getTransferDate());
        entity.setClaimDate(request.getClaimDate());
        entity.setApprovedExtendDays(request.getApprovedExtendDays());
        entity.setOwnerId(request.getOwnerId());
        entity.setManagerId(request.getManagerId());
        entity.setOfficeId(request.getOfficeId());
        entity.setRegionId(request.getRegionId());
        entity.setDeptId(request.getDeptId());
        entity.setDeptName(request.getDeptName());
        entity.setRemark(request.getRemark());
        entity.setStatus(request.getStatus());
        entity.setProtectionStatus(request.getProtectionStatus());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        entity.setDeleted(request.getDeleted());
        entity.setOwnerName(request.getOwnerName());
        entity.setManagerName(request.getManagerName());
        entity.setOfficeName(request.getOfficeName());
        entity.setRegionName(request.getRegionName());
        return entity;
    }

    public static CustomerResponse toCustomerResponse(BizCustomer customer) {
        if (customer == null) {
            return null;
        }
        CustomerResponse response = new CustomerResponse();
        response.setId(customer.getId());
        response.setCustomerCode(customer.getCustomerCode());
        response.setCustomerName(customer.getCustomerName());
        response.setNameNorm(customer.getNameNorm());
        response.setDupExempt(customer.getDupExempt());
        response.setDeletedAt(customer.getDeletedAt());
        response.setDeletedBy(customer.getDeletedBy());
        response.setDeletedReason(customer.getDeletedReason());
        response.setDeleteSource(customer.getDeleteSource());
        response.setAlias(customer.getAlias());
        response.setInvoiceName(customer.getInvoiceName());
        response.setIndustry(customer.getIndustry());
        response.setDevType(customer.getDevType());
        response.setGroupName(customer.getGroupName());
        response.setGroupId(customer.getGroupId());
        response.setBranchCompany(customer.getBranchCompany());
        response.setLegalEntityId(customer.getLegalEntityId());
        response.setUnitName(customer.getUnitName());
        response.setCapacity(customer.getCapacity());
        response.setProvince(customer.getProvince());
        response.setCity(customer.getCity());
        response.setDistrict(customer.getDistrict());
        response.setAddress(customer.getAddress());
        response.setHasTerminal(customer.getHasTerminal());
        response.setRegisterDate(customer.getRegisterDate());
        response.setLastInvoiceDate(customer.getLastInvoiceDate());
        response.setExpireDate(customer.getExpireDate());
        response.setAdjustDate(customer.getAdjustDate());
        response.setTransferDate(customer.getTransferDate());
        response.setClaimDate(customer.getClaimDate());
        response.setApprovedExtendDays(customer.getApprovedExtendDays());
        response.setOwnerId(customer.getOwnerId());
        response.setManagerId(customer.getManagerId());
        response.setOfficeId(customer.getOfficeId());
        response.setRegionId(customer.getRegionId());
        response.setDeptId(customer.getDeptId());
        response.setDeptName(customer.getDeptName());
        response.setRemark(customer.getRemark());
        response.setStatus(customer.getStatus());
        response.setProtectionStatus(customer.getProtectionStatus());
        response.setCreatedAt(customer.getCreatedAt());
        response.setUpdatedAt(customer.getUpdatedAt());
        response.setDeleted(customer.getDeleted());
        response.setOwnerName(customer.getOwnerName());
        response.setManagerName(customer.getManagerName());
        response.setOfficeName(customer.getOfficeName());
        response.setRegionName(customer.getRegionName());
        return response;
    }

    public static BizCustomerIndicator toIndicatorEntity(CustomerIndicatorRequest request) {
        if (request == null) {
            return null;
        }
        BizCustomerIndicator entity = new BizCustomerIndicator();
        entity.setId(request.getId());
        entity.setCustomerId(request.getCustomerId());
        entity.setRelationshipScore(request.getRelationshipScore());
        entity.setIndicator02(request.getIndicator02());
        entity.setIndicator03(request.getIndicator03());
        entity.setIndicator04(request.getIndicator04());
        entity.setIndicator05(request.getIndicator05());
        entity.setIndicator06(request.getIndicator06());
        entity.setIsCore(request.getIsCore());
        entity.setCoreType(request.getCoreType());
        entity.setUpdatedBy(request.getUpdatedBy());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        return entity;
    }

    public static CustomerIndicatorResponse toIndicatorResponse(BizCustomerIndicator indicator) {
        if (indicator == null) {
            return null;
        }
        CustomerIndicatorResponse response = new CustomerIndicatorResponse();
        response.setId(indicator.getId());
        response.setCustomerId(indicator.getCustomerId());
        response.setRelationshipScore(indicator.getRelationshipScore());
        response.setIndicator02(indicator.getIndicator02());
        response.setIndicator03(indicator.getIndicator03());
        response.setIndicator04(indicator.getIndicator04());
        response.setIndicator05(indicator.getIndicator05());
        response.setIndicator06(indicator.getIndicator06());
        response.setIsCore(indicator.getIsCore());
        response.setCoreType(indicator.getCoreType());
        response.setUpdatedBy(indicator.getUpdatedBy());
        response.setCreatedAt(indicator.getCreatedAt());
        response.setUpdatedAt(indicator.getUpdatedAt());
        return response;
    }

    public static BizCustomerLog toLogEntity(CustomerLogRequest request) {
        if (request == null) {
            return null;
        }
        BizCustomerLog entity = new BizCustomerLog();
        entity.setId(request.getId());
        entity.setCustomerId(request.getCustomerId());
        entity.setUserId(request.getUserId());
        entity.setLogType(request.getLogType());
        entity.setContent(request.getContent());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUserName(request.getUserName());
        return entity;
    }

    public static CustomerLogResponse toLogResponse(BizCustomerLog log) {
        if (log == null) {
            return null;
        }
        CustomerLogResponse response = new CustomerLogResponse();
        response.setId(log.getId());
        response.setCustomerId(log.getCustomerId());
        response.setUserId(log.getUserId());
        response.setLogType(log.getLogType());
        response.setContent(log.getContent());
        response.setCreatedAt(log.getCreatedAt());
        response.setUserName(log.getUserName());
        return response;
    }

    public static CustomerEventResponse toEventResponse(BizCustomerEvent event) {
        if (event == null) {
            return null;
        }
        CustomerEventResponse response = new CustomerEventResponse();
        response.setId(event.getId());
        response.setCustomerId(event.getCustomerId());
        response.setEventType(event.getEventType());
        response.setEventDate(event.getEventDate());
        response.setDetail(event.getDetail());
        response.setOldValue(event.getOldValue());
        response.setNewValue(event.getNewValue());
        response.setCreatedBy(event.getCreatedBy());
        response.setCreatedAt(event.getCreatedAt());
        response.setCreatedByName(event.getCreatedByName());
        return response;
    }

    public static InvoiceResponse toInvoiceResponse(BizInvoice invoice) {
        if (invoice == null) {
            return null;
        }
        InvoiceResponse response = new InvoiceResponse();
        response.setId(invoice.getId());
        response.setCustomerId(invoice.getCustomerId());
        response.setInvoiceDate(invoice.getInvoiceDate());
        response.setInvoiceNumber(invoice.getInvoiceNumber());
        response.setInvoiceType(invoice.getInvoiceType());
        response.setInvoiceCompany(invoice.getInvoiceCompany());
        response.setAmount(invoice.getAmount());
        response.setCreatedBy(invoice.getCreatedBy());
        response.setCreatedAt(invoice.getCreatedAt());
        response.setUpdatedAt(invoice.getUpdatedAt());
        response.setDeleted(invoice.getDeleted());
        response.setCreatedByName(invoice.getCreatedByName());
        response.setStatus(invoice.getStatus());
        response.setSource(invoice.getSource());
        response.setConfirmedBy(invoice.getConfirmedBy());
        response.setConfirmedAt(invoice.getConfirmedAt());
        response.setVoidedReason(invoice.getVoidedReason());
        return response;
    }

    public static CustomerShareResponse toShareResponse(BizCustomerShare share) {
        if (share == null) {
            return null;
        }
        CustomerShareResponse response = new CustomerShareResponse();
        response.setId(share.getId());
        response.setCustomerId(share.getCustomerId());
        response.setSharedToUserId(share.getSharedToUserId());
        response.setSharedByUserId(share.getSharedByUserId());
        response.setCreatedAt(share.getCreatedAt());
        response.setSharedToUserName(share.getSharedToUserName());
        return response;
    }

    public static BizContact toContactEntity(ContactRequest request) {
        if (request == null) {
            return null;
        }
        BizContact entity = new BizContact();
        entity.setId(request.getId());
        entity.setCustomerId(request.getCustomerId());
        entity.setName(request.getName());
        entity.setPosition(request.getPosition());
        entity.setPhone(request.getPhone());
        entity.setRemark(request.getRemark());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        entity.setDeleted(request.getDeleted());
        return entity;
    }

    public static ContactResponse toContactResponse(BizContact contact) {
        if (contact == null) {
            return null;
        }
        ContactResponse response = new ContactResponse();
        response.setId(contact.getId());
        response.setCustomerId(contact.getCustomerId());
        response.setName(contact.getName());
        response.setPosition(contact.getPosition());
        response.setPhone(contact.getPhone());
        response.setRemark(contact.getRemark());
        response.setCreatedAt(contact.getCreatedAt());
        response.setUpdatedAt(contact.getUpdatedAt());
        response.setDeleted(contact.getDeleted());
        return response;
    }

    public static PaymentResponse toPaymentResponse(BizPayment payment) {
        if (payment == null) {
            return null;
        }
        PaymentResponse response = new PaymentResponse();
        response.setId(payment.getId());
        response.setCustomerId(payment.getCustomerId());
        response.setPaymentDate(payment.getPaymentDate());
        response.setPaymentAmount(payment.getPaymentAmount());
        response.setPaymentMethod(payment.getPaymentMethod());
        response.setRemark(payment.getRemark());
        response.setCreatedBy(payment.getCreatedBy());
        response.setCreatedAt(payment.getCreatedAt());
        response.setUpdatedAt(payment.getUpdatedAt());
        response.setDeleted(payment.getDeleted());
        response.setCreatedByName(payment.getCreatedByName());
        response.setStatus(payment.getStatus());
        response.setSource(payment.getSource());
        response.setConfirmedBy(payment.getConfirmedBy());
        response.setConfirmedAt(payment.getConfirmedAt());
        response.setVoidedReason(payment.getVoidedReason());
        return response;
    }

    public static List<CustomerLogResponse> toLogResponses(List<BizCustomerLog> logs) {
        if (logs == null) {
            return null;
        }
        return logs.stream().map(CustomerFacade::toLogResponse).toList();
    }

    public static List<CustomerEventResponse> toEventResponses(List<BizCustomerEvent> events) {
        if (events == null) {
            return null;
        }
        return events.stream().map(CustomerFacade::toEventResponse).toList();
    }

    public static List<InvoiceResponse> toInvoiceResponses(List<BizInvoice> invoices) {
        if (invoices == null) {
            return null;
        }
        return invoices.stream().map(CustomerFacade::toInvoiceResponse).toList();
    }

    public static List<CustomerShareResponse> toShareResponses(List<BizCustomerShare> shares) {
        if (shares == null) {
            return null;
        }
        return shares.stream().map(CustomerFacade::toShareResponse).toList();
    }

    public static List<ContactResponse> toContactResponses(List<BizContact> contacts) {
        if (contacts == null) {
            return null;
        }
        return contacts.stream().map(CustomerFacade::toContactResponse).toList();
    }

    public static List<PaymentResponse> toPaymentResponses(List<BizPayment> payments) {
        if (payments == null) {
            return null;
        }
        return payments.stream().map(CustomerFacade::toPaymentResponse).toList();
    }
}
