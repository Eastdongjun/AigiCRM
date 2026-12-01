package com.aigicrm.module.customer.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;
import java.time.LocalDate;

/** 【客户导入对齐 2026-12-01】导入模板列=客户导出主表列(字面一致, 28 列同序同名, 裁决 Q1=C)。
 *  <p>分三段：</p>
 *  <ul>
 *    <li>可填列：导入实际消费(客户名称/别名/开票名称/行业/开发类型/集团/分公司/单位/产能/省市县/厂址/终端/注册日/备注/负责人)；</li>
 *    <li>系统列：仅模板占位, 填写说明标注「系统自动请留空」, 解析跳过(编号/最近开票日期/到期日/捞取到期日/转移日/捞取日期/状态/保护状态/管理上级/办事处/大区)——
 *        其中最近开票日期自 2026-09-24 裁决起创建一律清空(纯推导), 到期日=开票推导+审批延期, 捞取/转移为公海事件, 编号取号生成；</li>
 *    <li>负责人=按姓名指定(裁决 Q2=B 2026-12-01): 须唯一在职且有客户查看权限, 留空=导入操作人本人。</li>
 *  </ul>
 *  <p>⚠️ 字段顺序即模板列序(EasyExcel 按声明序读写), 与 {@link com.aigicrm.module.customer.entity.BizCustomer}
 *  的导出列序逐列对齐, 有 CustomerImportAlignTest 契约钉住, 不可乱序。</p> */
@Data
public class CustomerImportDTO {
    // ── 系统列(占位, 跳过) ──
    @ExcelProperty("编号")
    private String customerCode;

    // ── 可填列 ──
    @ExcelProperty("客户名称")
    private String customerName;

    @ExcelProperty("别名")
    private String alias;

    @ExcelProperty("开票名称")
    private String invoiceName;

    @ExcelProperty("行业")
    private String industry;

    @ExcelProperty("开发类型")
    private String devType;

    @ExcelProperty("所属集团")
    private String groupName;

    @ExcelProperty("所属分公司")
    private String branchCompany;

    @ExcelProperty("所属单位")
    private String unitName;

    @ExcelProperty("产能")
    private String capacity;

    @ExcelProperty("省")
    private String province;

    @ExcelProperty("市")
    private String city;

    @ExcelProperty("县")
    private String district;

    @ExcelProperty("厂址")
    private String address;

    @ExcelProperty("终端")
    private Integer hasTerminal;

    @ExcelProperty("注册日")
    private LocalDate registerDate;

    // ── 系统列(占位, 跳过) ──
    @ExcelProperty("最近开票日期")
    private LocalDate lastInvoiceDate;

    @ExcelProperty("到期日")
    private LocalDate expireDate;

    @ExcelProperty("捞取到期日")
    private LocalDate adjustDate;

    @ExcelProperty("转移日")
    private LocalDate transferDate;

    @ExcelProperty("捞取日期")
    private LocalDate claimDate;

    // ── 可填列 ──
    @ExcelProperty("备注")
    private String remark;

    // ── 系统列(占位, 跳过) ──
    @ExcelProperty("状态")
    private String status;

    @ExcelProperty("保护状态")
    private String protectionStatus;

    // ── 负责人: 按姓名指定(Q2=B), 空白=导入操作人 ──
    @ExcelProperty("负责人")
    private String ownerName;

    // ── 系统列(占位, 跳过) ──
    @ExcelProperty("管理上级")
    private String managerName;

    @ExcelProperty("办事处")
    private String officeName;

    @ExcelProperty("大区")
    private String regionName;
}
