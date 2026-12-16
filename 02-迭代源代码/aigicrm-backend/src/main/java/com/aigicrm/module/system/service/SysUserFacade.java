package com.aigicrm.module.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.module.system.dto.SysUserRequest;
import com.aigicrm.module.system.dto.SysUserResponse;
import com.aigicrm.module.system.entity.SysUser;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Objects;

/**
 * 人员控制器七个接口的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，高风险批）：
 * 新增 / 编辑的入参、分页和详情的出参与实体之间做转换；其余本来就不碰实体的入参出参原样转给服务。原来的 {@link SysUserService} 不动。
 * 入口上「是不是管理员、管不管得了这个人」的判定留在控制器里——权限矩阵有读源码的钉，要求它们在那儿。
 * 口令和两个微信编号靠 Request / Response 上的 {@code @JsonIgnore} 不收不发，转换时只是照原样带着。
 */
@Service
@RequiredArgsConstructor
public class SysUserFacade {

    private final SysUserService userService;

    public IPage<SysUserResponse> page(int current, int size, String keyword, String deptIds, Integer status) {
        IPage<SysUser> page = userService.page(current, size, keyword, deptIds, status);
        // 就在服务给的那个分页对象上把记录换掉（MyBatis-Plus 自带的 convert）：分页对象本身原样发出去，外面这层的 JSON 不变
        return page == null ? null : page.convert(SysUserFacade::toResponse);
    }

    public SysUserResponse getById(Long id) {
        return toResponse(userService.getById(id));
    }

    /** 服务返回的是随机初始口令，原样交给控制器发出去 */
    public String create(SysUserRequest user) {
        return userService.create(toEntity(user));
    }

    /** 编号取路径上的那一个，其余取请求体的 */
    public void update(Long id, SysUserRequest user) {
        SysUser entity = Objects.requireNonNull(toEntity(user));
        entity.setId(id);
        userService.update(entity);
    }

    /** 服务返回的是新的随机口令，原样交给控制器发出去 */
    public String resetPassword(Long id) {
        return userService.resetPassword(id);
    }

    public void changePassword(Long userId, String oldPassword, String newPassword) {
        userService.changePassword(userId, oldPassword, newPassword);
    }

    /** 服务返回的是「名下没进公海的归档客户数」，原样交给控制器发出去 */
    public int deleteUser(Long id) {
        return userService.deleteUser(id);
    }

    /** 下面两个是转换。null 进 null 出；公开静态，钉直接调它们 */
    public static SysUser toEntity(SysUserRequest request) {
        if (request == null) {
            return null;
        }
        SysUser entity = new SysUser();
        entity.setId(request.getId());
        entity.setUsername(request.getUsername());
        entity.setPassword(request.getPassword());
        entity.setRealName(request.getRealName());
        entity.setPhone(request.getPhone());
        entity.setEmail(request.getEmail());
        entity.setWechatOpenid(request.getWechatOpenid());
        entity.setWechatUnionid(request.getWechatUnionid());
        entity.setAvatar(request.getAvatar());
        entity.setDeptId(request.getDeptId());
        entity.setOfficeId(request.getOfficeId());
        entity.setOrgId(request.getOrgId());
        entity.setManagerId(request.getManagerId());
        entity.setDataScopeOverride(request.getDataScopeOverride());
        entity.setLeaveStatus(request.getLeaveStatus());
        entity.setLeaveDate(request.getLeaveDate());
        entity.setLeaveReason(request.getLeaveReason());
        entity.setPwdChangedAt(request.getPwdChangedAt());
        entity.setPermVersion(request.getPermVersion());
        entity.setPwdResetRequired(request.getPwdResetRequired());
        entity.setStorageQuota(request.getStorageQuota());
        entity.setStorageUsed(request.getStorageUsed());
        entity.setStatus(request.getStatus());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        entity.setDeleted(request.getDeleted());
        entity.setDeptName(request.getDeptName());
        entity.setOfficeName(request.getOfficeName());
        entity.setRoleName(request.getRoleName());
        entity.setRoleId(request.getRoleId());
        entity.setManagerName(request.getManagerName());
        entity.setOrgIds(request.getOrgIds());
        entity.setRoleIds(request.getRoleIds());
        entity.setAccountKind(request.getAccountKind());
        return entity;
    }

    public static SysUserResponse toResponse(SysUser user) {
        if (user == null) {
            return null;
        }
        SysUserResponse response = new SysUserResponse();
        response.setId(user.getId());
        response.setUsername(user.getUsername());
        response.setPassword(user.getPassword());
        response.setRealName(user.getRealName());
        response.setPhone(user.getPhone());
        response.setEmail(user.getEmail());
        response.setWechatOpenid(user.getWechatOpenid());
        response.setWechatUnionid(user.getWechatUnionid());
        response.setAvatar(user.getAvatar());
        response.setDeptId(user.getDeptId());
        response.setOfficeId(user.getOfficeId());
        response.setOrgId(user.getOrgId());
        response.setManagerId(user.getManagerId());
        response.setDataScopeOverride(user.getDataScopeOverride());
        response.setLeaveStatus(user.getLeaveStatus());
        response.setLeaveDate(user.getLeaveDate());
        response.setLeaveReason(user.getLeaveReason());
        response.setPwdChangedAt(user.getPwdChangedAt());
        response.setPermVersion(user.getPermVersion());
        response.setPwdResetRequired(user.getPwdResetRequired());
        response.setStorageQuota(user.getStorageQuota());
        response.setStorageUsed(user.getStorageUsed());
        response.setStatus(user.getStatus());
        response.setCreatedAt(user.getCreatedAt());
        response.setUpdatedAt(user.getUpdatedAt());
        response.setDeleted(user.getDeleted());
        response.setDeptName(user.getDeptName());
        response.setOfficeName(user.getOfficeName());
        response.setRoleName(user.getRoleName());
        response.setRoleId(user.getRoleId());
        response.setManagerName(user.getManagerName());
        response.setOrgIds(user.getOrgIds());
        response.setRoleIds(user.getRoleIds());
        response.setAccountKind(user.getAccountKind());
        return response;
    }
}
