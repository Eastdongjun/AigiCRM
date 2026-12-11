package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.dto.SysRoleRequest;
import com.aigicrm.module.system.dto.SysRoleResponse;
import com.aigicrm.module.system.entity.SysRole;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * 角色七个接口的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 入参、出参和实体之间做转换，原来控制器里落在实体上的那点校验原样搬到这里，
 * 让控制器不直接用实体。原来的 {@link SysRoleService} 不动。
 */
@Service
@RequiredArgsConstructor
public class SysRoleFacade {

    private final SysRoleService roleService;

    public List<SysRoleResponse> list() {
        return toResponses(roleService.list());
    }

    public SysRoleResponse getById(Long id) {
        return toResponse(roleService.getById(id));
    }

    /** 这个角色「自定义组织」集合里的组织编号。角色不存在时和原来一样回「角色不存在」 */
    public List<Long> orgIdsOf(Long id) {
        SysRole role = roleService.getById(id);
        if (role == null) {
            throw new BusinessException("角色不存在");
        }
        return role.getOrgIds();
    }

    public void updateOrgs(Long id, List<Long> orgIds) {
        roleService.updateOrgs(id, orgIds);
    }

    public void create(SysRoleRequest role) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺名/编码直达 DB NOT NULL 报 500，前置 400
        if (role == null || role.getRoleName() == null || role.getRoleName().isBlank()) {
            throw new BusinessException(400, "角色名称不能为空");
        }
        if (role.getRoleCode() == null || role.getRoleCode().isBlank()) {
            throw new BusinessException(400, "角色编码不能为空");
        }
        roleService.create(toEntity(role));
    }

    public void update(Long id, SysRoleRequest role) {
        SysRole entity = Objects.requireNonNull(toEntity(role));
        entity.setId(id);
        roleService.update(entity);
    }

    public void delete(Long id) {
        roleService.delete(id);
    }

    /** 下面三个是转换。null 进 null 出；公开静态，钉直接调它们 */
    public static SysRole toEntity(SysRoleRequest request) {
        if (request == null) {
            return null;
        }
        SysRole entity = new SysRole();
        entity.setId(request.getId());
        entity.setRoleName(request.getRoleName());
        entity.setRoleCode(request.getRoleCode());
        entity.setDescription(request.getDescription());
        entity.setDataScope(request.getDataScope());
        entity.setOrgId(request.getOrgId());
        entity.setGroupId(request.getGroupId());
        entity.setSortOrder(request.getSortOrder());
        entity.setStatus(request.getStatus());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        entity.setMenuIds(request.getMenuIds());
        entity.setOrgIds(request.getOrgIds());
        return entity;
    }

    public static SysRoleResponse toResponse(SysRole role) {
        if (role == null) {
            return null;
        }
        SysRoleResponse response = new SysRoleResponse();
        response.setId(role.getId());
        response.setRoleName(role.getRoleName());
        response.setRoleCode(role.getRoleCode());
        response.setDescription(role.getDescription());
        response.setDataScope(role.getDataScope());
        response.setOrgId(role.getOrgId());
        response.setGroupId(role.getGroupId());
        response.setSortOrder(role.getSortOrder());
        response.setStatus(role.getStatus());
        response.setCreatedAt(role.getCreatedAt());
        response.setUpdatedAt(role.getUpdatedAt());
        response.setMenuIds(role.getMenuIds());
        response.setOrgIds(role.getOrgIds());
        return response;
    }

    public static List<SysRoleResponse> toResponses(List<SysRole> roles) {
        if (roles == null) {
            return null;
        }
        return roles.stream().map(SysRoleFacade::toResponse).toList();
    }
}
