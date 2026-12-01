package com.aigicrm.module.sea.dto;

import com.alibaba.excel.annotation.ExcelProperty;

import java.time.LocalDate;

/** 【SEA-EXPORT-DELTA-20261201】公海列表导出主表行（11 列，公海视角）。
 *  池状态出中文走数据字典 sea_pool_status（缺码原样透出）；入池原因库里已是中文原样导出；
 *  入池天数=导出当日−enterDate（在天数由导出服务计算）。写出纯值对象，不做转换。 */
public class SeaPoolExportRow {

    @ExcelProperty("客户编号")
    private String customerCode;
    @ExcelProperty("客户名称")
    private String customerName;
    @ExcelProperty("行业")
    private String industry;
    @ExcelProperty("公海池")
    private String poolName;
    @ExcelProperty("办事处")
    private String officeName;
    @ExcelProperty("大区")
    private String regionName;
    @ExcelProperty("原负责人")
    private String originalOwnerName;
    @ExcelProperty("进入时间")
    private LocalDate enterDate;
    @ExcelProperty("入池天数")
    private Integer daysInSea;
    @ExcelProperty("入池原因")
    private String enterReason;
    @ExcelProperty("池状态")
    private String status;

    public String getCustomerCode() { return customerCode; }
    public void setCustomerCode(String customerCode) { this.customerCode = customerCode; }
    public String getCustomerName() { return customerName; }
    public void setCustomerName(String customerName) { this.customerName = customerName; }
    public String getIndustry() { return industry; }
    public void setIndustry(String industry) { this.industry = industry; }
    public String getPoolName() { return poolName; }
    public void setPoolName(String poolName) { this.poolName = poolName; }
    public String getOfficeName() { return officeName; }
    public void setOfficeName(String officeName) { this.officeName = officeName; }
    public String getRegionName() { return regionName; }
    public void setRegionName(String regionName) { this.regionName = regionName; }
    public String getOriginalOwnerName() { return originalOwnerName; }
    public void setOriginalOwnerName(String originalOwnerName) { this.originalOwnerName = originalOwnerName; }
    public LocalDate getEnterDate() { return enterDate; }
    public void setEnterDate(LocalDate enterDate) { this.enterDate = enterDate; }
    public Integer getDaysInSea() { return daysInSea; }
    public void setDaysInSea(Integer daysInSea) { this.daysInSea = daysInSea; }
    public String getEnterReason() { return enterReason; }
    public void setEnterReason(String enterReason) { this.enterReason = enterReason; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
