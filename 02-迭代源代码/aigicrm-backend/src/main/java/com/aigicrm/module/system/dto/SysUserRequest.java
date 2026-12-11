package com.aigicrm.module.system.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 人员新增、编辑接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，高风险批）。
 * 字段与 {@code SysUser} 逐个同名同类型、Jackson 注解也一致（登记簿的四枚钉逐对比），只为让控制器不直接用实体；
 * 同一段请求体读进来的结果和原来一样。
 * 口令和两个微信编号照实体上的样子标着 {@code @JsonIgnore}：请求体里带了也不绑——这是这个控制器最要紧的一条，别去掉。
 * 不加任何方法。
 */
@Data
public class SysUserRequest {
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
    /** 自定义数据范围时勾选的组织编号 */
    private List<Long> orgIds;
    /** 角色编号列表；空时回退单值 roleId */
    private List<Long> roleIds;
    private String accountKind;
}
