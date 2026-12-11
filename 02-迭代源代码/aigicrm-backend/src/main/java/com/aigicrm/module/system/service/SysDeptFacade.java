package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.dto.SysDeptRequest;
import com.aigicrm.module.system.dto.SysDeptResponse;
import com.aigicrm.module.system.entity.SysDept;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 部门接口里和实体有关的那几个的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 入参、出参和实体之间做转换，原来控制器里落在实体上的那点校验原样搬到这里，
 * 让控制器不直接用实体。原来的 {@link SysDeptService} 不动。
 *
 * <p>部门是树：出参、入参的子节点都逐层转，没有哪一层是「类型强转一下、里面还是实体」。</p>
 */
@Service
@RequiredArgsConstructor
public class SysDeptFacade {

    private final SysDeptService deptService;

    public List<SysDeptResponse> tree() {
        return toResponses(deptService.tree());
    }

    public List<SysDeptResponse> list() {
        return toResponses(deptService.list());
    }

    public void create(SysDeptRequest dept) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺名直达 DB NOT NULL 报 500，前置 400
        if (dept == null || dept.getDeptName() == null || dept.getDeptName().isBlank()) {
            throw new BusinessException(400, "部门名称不能为空");
        }
        deptService.create(toEntity(dept));
    }

    public void update(Long id, SysDeptRequest dept) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象拼出空 SET 的 UPDATE(MybatisPlusException)报 500，前置 400
        if (dept == null || dept.getDeptName() == null || dept.getDeptName().isBlank()) {
            throw new BusinessException(400, "部门名称不能为空");
        }
        SysDept entity = toEntity(dept);
        entity.setId(id);
        deptService.update(entity);
    }

    public void delete(Long id) {
        deptService.delete(id);
    }

    /** 下面四个是转换。null 进 null 出；公开静态，钉直接调它们 */
    public static SysDept toEntity(SysDeptRequest request) {
        if (request == null) {
            return null;
        }
        SysDept entity = new SysDept();
        entity.setId(request.getId());
        entity.setParentId(request.getParentId());
        entity.setGroupId(request.getGroupId());
        entity.setLegalEntityId(request.getLegalEntityId());
        entity.setDeptName(request.getDeptName());
        entity.setDeptCode(request.getDeptCode());
        entity.setDeptType(request.getDeptType());
        entity.setLeaderId(request.getLeaderId());
        entity.setSortOrder(request.getSortOrder());
        entity.setStatus(request.getStatus());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        entity.setLeaderName(request.getLeaderName());
        entity.setChildren(request.getChildren() == null ? null
                : request.getChildren().stream().map(SysDeptFacade::toEntity).toList());
        return entity;
    }

    public static SysDeptResponse toResponse(SysDept dept) {
        if (dept == null) {
            return null;
        }
        SysDeptResponse response = new SysDeptResponse();
        response.setId(dept.getId());
        response.setParentId(dept.getParentId());
        response.setGroupId(dept.getGroupId());
        response.setLegalEntityId(dept.getLegalEntityId());
        response.setDeptName(dept.getDeptName());
        response.setDeptCode(dept.getDeptCode());
        response.setDeptType(dept.getDeptType());
        response.setLeaderId(dept.getLeaderId());
        response.setSortOrder(dept.getSortOrder());
        response.setStatus(dept.getStatus());
        response.setCreatedAt(dept.getCreatedAt());
        response.setUpdatedAt(dept.getUpdatedAt());
        response.setLeaderName(dept.getLeaderName());
        response.setChildren(dept.getChildren() == null ? null
                : dept.getChildren().stream().map(SysDeptFacade::toResponse).toList());
        return response;
    }

    public static List<SysDeptResponse> toResponses(List<SysDept> depts) {
        if (depts == null) {
            return null;
        }
        return depts.stream().map(SysDeptFacade::toResponse).toList();
    }
}
