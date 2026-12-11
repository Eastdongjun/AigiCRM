package com.aigicrm.module.customer.dto;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用户新建、编辑客户接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizCustomer} 逐个同名同类型——不入库的负责人姓名、办事处名这些也在：请求体里给了它们，原来也是照读不误。
 * 只为让控制器不直接用实体；同一段请求体读进来、转成实体之后的结果和原来一样。不加任何方法。
 */
@Data
public class CustomerRequest {
    private Long id;
    private String customerCode;
    private String customerName;
    private String nameNorm;
    private Integer dupExempt;
    private LocalDateTime deletedAt;
    private Long deletedBy;
    private String deletedReason;
    private String deleteSource;
    private String alias;
    private String invoiceName;
    private String industry;
    private String devType;
    private String groupName;
    private Long groupId;
    private String branchCompany;
    private Long legalEntityId;
    private String unitName;
    private String capacity;
    private String province;
    private String city;
    private String district;
    private String address;
    private Integer hasTerminal;
    private LocalDate registerDate;
    private LocalDate lastInvoiceDate;
    private LocalDate expireDate;
    private LocalDate adjustDate;
    private LocalDate transferDate;
    private LocalDate claimDate;
    private Integer approvedExtendDays;
    private Long ownerId;
    private Long managerId;
    private Long officeId;
    private Long regionId;
    private Long deptId;
    private String deptName;
    private String remark;
    private String status;
    private String protectionStatus;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Integer deleted;
    private String ownerName;
    private String managerName;
    private String officeName;
    private String regionName;
}
