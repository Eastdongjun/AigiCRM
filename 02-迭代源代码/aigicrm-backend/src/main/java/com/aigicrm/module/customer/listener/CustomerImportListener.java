package com.aigicrm.module.customer.listener;

import com.alibaba.excel.context.AnalysisContext;
import com.alibaba.excel.read.listener.ReadListener;
import com.aigicrm.module.customer.dto.CustomerImportDTO;
import com.aigicrm.module.customer.dto.CustomerImportResult;
import com.aigicrm.module.customer.entity.BizCustomer;
import com.aigicrm.module.customer.service.CustomerWriteService;

import java.time.LocalDate;

public class CustomerImportListener implements ReadListener<CustomerImportDTO> {

    private final CustomerWriteService customerService;
    private final Long currentUserId;
    private final Long currentOfficeId;
    private final CustomerImportResult result;
    private int rowNum = 1; // header is row 1

    public CustomerImportListener(CustomerWriteService customerService,
                                  Long currentUserId, Long currentOfficeId,
                                  CustomerImportResult result) {
        this.customerService = customerService;
        this.currentUserId = currentUserId;
        this.currentOfficeId = currentOfficeId;
        this.result = result;
    }

    @Override
    public void invoke(CustomerImportDTO dto, AnalysisContext context) {
        rowNum++;
        // 【BS-D 2026-09-19】行数上限:超限中断解析(EasyExcel 捕获 invoke 异常即停止读取)
        com.aigicrm.common.util.ImportGuard.checkRow(rowNum);
        try {
            // 1. 校验必填字段
            if (dto.getCustomerName() == null || dto.getCustomerName().trim().isEmpty()) {
                addFailure(rowNum, null, "客户名称不能为空");
                return;
            }
            String name = dto.getCustomerName().trim();

            // 2. 检查重名（【2026-11-17】集团级归一化唯一，含历史豁免行）
            if (customerService.existsByNameGlobal(name, null)) {
                addFailure(rowNum, name, "客户名称已存在");
                return;
            }

            // 3. 转换为实体（系统列——编号/最近开票日期/到期日/捞取相关/状态/保护状态/管理上级/办事处/大区——
            //    按【客户导入对齐 2026-12-01 Q1=C】模板占位但不消费；别名自本单起可导入）
            BizCustomer customer = toEntity(dto);
            customer.setOfficeId(currentOfficeId);

            // 3.1 负责人按姓名指定（【客户导入对齐 2026-12-01 Q2=B】）, 留空时归导入操作人本人，
            // 查无、停用、重名、无客户查看权限的行一律失败——异常由下方 catch 转为行级失败
            Long ownerId = customerService.resolveOwnerByName(dto.getOwnerName());
            // 【PERM-CODE-TIER-DELTA-20261215】指定的负责人还要在导入人「客户导入」档位内(留空 = 归自己, 不判)
            if (ownerId != null) {
                assertOwnerInsideImportTier(ownerId, dto);
            }
            customer.setOwnerId(ownerId != null ? ownerId : currentUserId);

            // 4. 复用现有创建逻辑（create 内对缺失注册日做当天兜底; ownerAssignAllowed=true
            //    放行按姓名指定的负责人, M1 的 admin-only 限 PC 表单路径不变）
            boolean registerDateMissing = dto.getRegisterDate() == null;
            customerService.create(customer, true);
            result.setSuccessCount(result.getSuccessCount() + 1);
            if (registerDateMissing) {
                addWarning(rowNum, name, "未填写注册日期，已按导入日期 " + LocalDate.now() + " 兜底计算保护期");
            }

        } catch (Exception e) {
            String name = dto.getCustomerName() != null ? dto.getCustomerName().trim() : null;
            addFailure(rowNum, name, "导入失败: " + e.getMessage());
        }
    }

    @Override
    public void doAfterAllAnalysed(AnalysisContext context) {
        result.setTotalCount(rowNum - 1);
        result.setFailCount(result.getFailures().size());
    }

    private void addFailure(int row, String customerName, String reason) {
        result.getFailures().add(new CustomerImportResult.FailDetail(row, customerName, reason));
    }

    private void addWarning(int row, String customerName, String reason) {
        result.getWarnings().add(new CustomerImportResult.FailDetail(row, customerName, reason));
    }

    /**
     * 【PERM-CODE-TIER-DELTA-20261215】负责人不在导入人「客户导入」档位内时拒绝这一行，并把负责人姓名带在提示后面：
     * 一份文件里可能有好几行，要让人看得出是哪个人不在范围内
     */
    private void assertOwnerInsideImportTier(Long ownerId, CustomerImportDTO dto) {
        try {
            customerService.assertImportOwnerInRange(ownerId);
        } catch (com.aigicrm.common.BusinessException e) {
            throw new com.aigicrm.common.BusinessException(e.getCode(), e.getErrorCode(),
                    e.getMessage() + "：" + dto.getOwnerName().trim());
        }
    }

    private BizCustomer toEntity(CustomerImportDTO dto) {
        BizCustomer c = new BizCustomer();
        c.setCustomerName(dto.getCustomerName().trim());
        // 【客户导入对齐 2026-12-01】别名可导入(Q1=C 新开放); 最近开票日期不再落值——
        // create 按 2026-09-24 裁决对创建一律清空(纯推导字段), 模板已改标「系统自动请留空」
        c.setAlias(dto.getAlias());
        c.setInvoiceName(dto.getInvoiceName());
        c.setIndustry(dto.getIndustry());
        c.setDevType(dto.getDevType());
        c.setGroupName(dto.getGroupName());
        c.setBranchCompany(dto.getBranchCompany());
        c.setUnitName(dto.getUnitName());
        c.setCapacity(dto.getCapacity());
        c.setProvince(dto.getProvince());
        c.setCity(dto.getCity());
        c.setDistrict(dto.getDistrict());
        c.setAddress(dto.getAddress());
        c.setHasTerminal(dto.getHasTerminal() != null ? dto.getHasTerminal() : 0);
        c.setRegisterDate(dto.getRegisterDate());
        c.setRemark(dto.getRemark());
        return c;
    }

    public CustomerImportResult getResult() {
        return result;
    }
}
