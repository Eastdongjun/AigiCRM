package com.aigicrm.module.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 人员分页、详情接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，高风险批）。
 * 字段与 {@code SysUser} 逐个同名同类型、Jackson 注解也一致（登记簿的四枚钉逐对比），只为让控制器不直接用实体；
 * 发出去的 JSON 和原来一样。
 * 口令和两个微信编号照实体上的样子标着 {@code @JsonIgnore}：服务给的对象里填了也不发出去——这是这个控制器最要紧的一条，别去掉。
 * 不加任何方法。
 */
@Data
public class SysUserResponse {
    private Long id;
    private String username;
    @JsonIgnore
    private String password;
    private String realName;
    private String phone;
    private String email;
    @JsonIgnore
    private String wechatOpenid;
    @JsonIgnore
    private String wechatUnionid;
    private String avatar;
    private Long deptId;
    private Long officeId;
    private Long orgId;
    private Long managerId;
    private String dataScopeOverride;
    private String leaveStatus;
    private LocalDate leaveDate;
    private String leaveReason;
    private LocalDateTime pwdChangedAt;
    private Integer permVersion;
    private Integer pwdResetRequired;
    private Long storageQuota;
    private Long storageUsed;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Integer deleted;
    private String deptName;
    private String officeName;
    private String roleName;
    private Long roleId;
    private String managerName;
    private List<Long> orgIds;
    private List<Long> roleIds;
    private String accountKind;
}
