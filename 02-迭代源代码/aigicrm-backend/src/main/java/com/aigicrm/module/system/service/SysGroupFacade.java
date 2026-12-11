package com.aigicrm.module.system.service;

import com.aigicrm.module.system.dto.SysGroupRequest;
import com.aigicrm.module.system.dto.SysGroupResponse;
import com.aigicrm.module.system.entity.SysGroup;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * 集团四个接口的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 入参、出参和实体之间做转换，原来控制器里落在实体上的那点校验原样搬到这里，
 * 让控制器不直接用实体。原来的 {@link SysGroupService} 不动。
 */
@Service
@RequiredArgsConstructor
public class SysGroupFacade {

    private final SysGroupService groupService;

    public List<SysGroupResponse> list() {
        return toResponses(groupService.list());
    }

    public void create(SysGroupRequest group) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺名/编码直达 DB NOT NULL 报 500，前置 400
        if (group == null || group.getGroupName() == null || group.getGroupName().isBlank()) {
            throw new com.aigicrm.common.BusinessException(400, "集团名称不能为空");
        }
        if (group.getGroupCode() == null || group.getGroupCode().isBlank()) {
            throw new com.aigicrm.common.BusinessException(400, "集团编码不能为空");
        }
        groupService.create(toEntity(group));
    }

    public void update(Long id, SysGroupRequest group) {
        SysGroup entity = Objects.requireNonNull(toEntity(group));
        entity.setId(id);
        groupService.update(entity);
    }

    public void delete(Long id) {
        groupService.delete(id);
    }

    /** 下面两个是转换。null 进 null 出；公开静态，钉直接调它们 */
    public static SysGroup toEntity(SysGroupRequest request) {
        if (request == null) {
            return null;
        }
        SysGroup entity = new SysGroup();
        entity.setId(request.getId());
        entity.setGroupName(request.getGroupName());
        entity.setGroupCode(request.getGroupCode());
        entity.setDescription(request.getDescription());
        entity.setSortOrder(request.getSortOrder());
        entity.setStatus(request.getStatus());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        return entity;
    }

    public static SysGroupResponse toResponse(SysGroup group) {
        if (group == null) {
            return null;
        }
        SysGroupResponse response = new SysGroupResponse();
        response.setId(group.getId());
        response.setGroupName(group.getGroupName());
        response.setGroupCode(group.getGroupCode());
        response.setDescription(group.getDescription());
        response.setSortOrder(group.getSortOrder());
        response.setStatus(group.getStatus());
        response.setCreatedAt(group.getCreatedAt());
        response.setUpdatedAt(group.getUpdatedAt());
        return response;
    }

    public static List<SysGroupResponse> toResponses(List<SysGroup> groups) {
        if (groups == null) {
            return null;
        }
        return groups.stream().map(SysGroupFacade::toResponse).toList();
    }
}
