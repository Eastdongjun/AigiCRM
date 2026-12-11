package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.system.dto.SysDictDataRequest;
import com.aigicrm.module.system.dto.SysDictDataResponse;
import com.aigicrm.module.system.dto.SysDictTypeRequest;
import com.aigicrm.module.system.dto.SysDictTypeResponse;
import com.aigicrm.module.system.entity.SysDictData;
import com.aigicrm.module.system.entity.SysDictType;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 字典十个接口里碰实体的那九个的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 入参、出参和实体之间做转换，原来控制器里落在实体上的校验原样搬到这里，
 * 让控制器不直接用实体。原来的 {@link SysDictService} 不动。
 * 模块下拉那一个接口不碰实体，控制器照旧直接问服务。
 */
@Service
@RequiredArgsConstructor
public class SysDictFacade {

    private final SysDictService dictService;

    // ===== 字典类型 =====

    public List<SysDictTypeResponse> listTypes() {
        return toTypeResponses(dictService.listTypes());
    }

    public void createType(SysDictTypeRequest type) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺名/编码直达 DB NOT NULL 报 500，前置 400
        if (type == null || type.getDictName() == null || type.getDictName().isBlank()) {
            throw new BusinessException(400, "字典名称不能为空");
        }
        if (type.getDictCode() == null || type.getDictCode().isBlank()) {
            throw new BusinessException(400, "字典编码不能为空");
        }
        dictService.createType(toEntity(type));
    }

    public void updateType(Long id, SysDictTypeRequest type) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象拼出空 SET 的 UPDATE(MybatisPlusException)报 500，前置 400
        if (type == null || type.getDictName() == null || type.getDictName().isBlank()) {
            throw new BusinessException(400, "字典名称不能为空");
        }
        SysDictType entity = toEntity(type);
        entity.setId(id);
        dictService.updateType(entity);
    }

    public void deleteType(Long id) {
        dictService.deleteType(id);
    }

    // ===== 字典数据 =====

    public List<SysDictDataResponse> listDataByCode(String dictCode) {
        return toDataResponses(dictService.listDataByCode(dictCode));
    }

    public List<SysDictDataResponse> listDataByTypeId(Long typeId) {
        return toDataResponses(dictService.listDataByTypeId(typeId));
    }

    public void createData(SysDictDataRequest data) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺类型/标签直达 DB NOT NULL 报 500，前置 400
        if (data == null || data.getDictTypeId() == null) {
            throw new BusinessException(400, "所属字典类型不能为空");
        }
        if (data.getDictLabel() == null || data.getDictLabel().isBlank()) {
            throw new BusinessException(400, "字典标签不能为空");
        }
        dictService.createData(toEntity(data));
    }

    public void updateData(Long id, SysDictDataRequest data) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象拼出空 SET 的 UPDATE(MybatisPlusException)报 500，前置 400
        if (data == null || data.getDictLabel() == null || data.getDictLabel().isBlank()) {
            throw new BusinessException(400, "字典标签不能为空");
        }
        SysDictData entity = toEntity(data);
        entity.setId(id);
        dictService.updateData(entity);
    }

    public void deleteData(Long id) {
        dictService.deleteData(id);
    }

    /** 下面是转换。null 进 null 出；公开静态，钉直接调它们（类型、数据各一套，按参数区分） */
    public static SysDictType toEntity(SysDictTypeRequest request) {
        if (request == null) {
            return null;
        }
        SysDictType entity = new SysDictType();
        entity.setId(request.getId());
        entity.setDictName(request.getDictName());
        entity.setDictCode(request.getDictCode());
        entity.setModuleCode(request.getModuleCode());
        entity.setStatus(request.getStatus());
        entity.setBuiltIn(request.getBuiltIn());
        entity.setRemark(request.getRemark());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        return entity;
    }

    public static SysDictTypeResponse toResponse(SysDictType type) {
        if (type == null) {
            return null;
        }
        SysDictTypeResponse response = new SysDictTypeResponse();
        response.setId(type.getId());
        response.setDictName(type.getDictName());
        response.setDictCode(type.getDictCode());
        response.setModuleCode(type.getModuleCode());
        response.setStatus(type.getStatus());
        response.setBuiltIn(type.getBuiltIn());
        response.setRemark(type.getRemark());
        response.setCreatedAt(type.getCreatedAt());
        response.setUpdatedAt(type.getUpdatedAt());
        return response;
    }

    public static List<SysDictTypeResponse> toTypeResponses(List<SysDictType> types) {
        if (types == null) {
            return null;
        }
        return types.stream().map(type -> toResponse(type)).toList();
    }

    public static SysDictData toEntity(SysDictDataRequest request) {
        if (request == null) {
            return null;
        }
        SysDictData entity = new SysDictData();
        entity.setId(request.getId());
        entity.setDictTypeId(request.getDictTypeId());
        entity.setDictLabel(request.getDictLabel());
        entity.setDictValue(request.getDictValue());
        entity.setSortOrder(request.getSortOrder());
        entity.setStatus(request.getStatus());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        return entity;
    }

    public static SysDictDataResponse toResponse(SysDictData data) {
        if (data == null) {
            return null;
        }
        SysDictDataResponse response = new SysDictDataResponse();
        response.setId(data.getId());
        response.setDictTypeId(data.getDictTypeId());
        response.setDictLabel(data.getDictLabel());
        response.setDictValue(data.getDictValue());
        response.setSortOrder(data.getSortOrder());
        response.setStatus(data.getStatus());
        response.setCreatedAt(data.getCreatedAt());
        response.setUpdatedAt(data.getUpdatedAt());
        return response;
    }

    public static List<SysDictDataResponse> toDataResponses(List<SysDictData> items) {
        if (items == null) {
            return null;
        }
        return items.stream().map(item -> toResponse(item)).toList();
    }
}
