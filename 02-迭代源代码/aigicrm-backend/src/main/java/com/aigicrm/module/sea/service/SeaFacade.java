package com.aigicrm.module.sea.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.common.BusinessException;
import com.aigicrm.module.sea.dto.SeaConfigRequest;
import com.aigicrm.module.sea.dto.SeaConfigResponse;
import com.aigicrm.module.sea.dto.SeaPoolResponse;
import com.aigicrm.module.sea.entity.BizSeaConfig;
import com.aigicrm.module.sea.entity.BizSeaPool;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 公海控制器的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）：碰实体的五处——公海列表的记录、池配置的两个列表、
 * 池配置的新建 / 编辑——入参、出参和实体之间在这里做转换，让控制器不直接用实体。
 * 原来的 SeaService、SeaConfigService 不动；其余接口（统计、删除池里的客户、导入、导出、组织树、捞取记录、删除池配置）
 * 本来就不碰实体，照旧直接问服务。
 */
@Service
@RequiredArgsConstructor
public class SeaFacade {

    private final SeaService seaService;
    private final SeaConfigService seaConfigService;

    /** 公海列表的分页参数：页码、页长加六个筛选项，照控制器收到的原样打包（照 ReminderFacade.PageQuery 的先例，收口 8 参签名） */
    public record PageQuery(int current, int size, String industry, String enterReason,
                            String keyword, Long poolId, Long deptId, String status) {
    }

    /** 页码、总数这些是服务给的、原样留着；记录在服务给的分页对象上原地逐条换成出参（分页对象是原地转的） */
    public IPage<SeaPoolResponse> page(PageQuery query) {
        IPage<BizSeaPool> page = seaService.page(query.current(), query.size(), query.industry(), query.enterReason(),
                query.keyword(), query.poolId(), query.deptId(), query.status());
        return page == null ? null : page.convert(SeaFacade::toResponse);
    }

    /** 全部公海池（配置管理页用，含禁用池） */
    public List<SeaConfigResponse> listConfigs() {
        return toResponses(seaConfigService.list());
    }

    /** 当前登录人可见、启用的池 */
    public List<SeaConfigResponse> listVisibleConfigs() {
        return toResponses(seaConfigService.listVisible());
    }

    /** 新建：与编辑同口径校验池名（【SEA-01 2026-12-30】空/空白名称不得落库）。 */
    public void createConfig(SeaConfigRequest config) {
        requirePoolName(config);
        seaConfigService.create(toEntity(config));
    }

    /**
     * 编辑。这一段校验逐字从控制器搬来：【六层验收 2026-11-08】空请求体拼出空 SET 的 UPDATE 会报 500，前置 400。
     * 编号取路径上的
     */
    public void updateConfig(Long id, SeaConfigRequest config) {
        requirePoolName(config);
        BizSeaConfig entity = toEntity(config);
        entity.setId(id);
        seaConfigService.update(entity);
    }

    /** 【SEA-01 2026-12-30】池名必填：null/空白/无请求体统一 400，新建与编辑共用。 */
    private static void requirePoolName(SeaConfigRequest config) {
        if (config == null || config.getPoolName() == null || config.getPoolName().isBlank()) {
            throw new BusinessException(400, "公海池名称不能为空");
        }
    }

    /** 下面四个是转换。null 进 null 出；公开静态，钉直接调它们 */
    public static BizSeaConfig toEntity(SeaConfigRequest request) {
        if (request == null) {
            return null;
        }
        BizSeaConfig entity = new BizSeaConfig();
        entity.setId(request.getId());
        entity.setPoolName(request.getPoolName());
        entity.setRegionIds(request.getRegionIds());
        entity.setViewRoleIds(request.getViewRoleIds());
        entity.setVisibleDeptIds(request.getVisibleDeptIds());
        entity.setVisibleUserIds(request.getVisibleUserIds());
        entity.setEditDeptIds(request.getEditDeptIds());
        entity.setEditUserIds(request.getEditUserIds());
        entity.setDeleteDeptIds(request.getDeleteDeptIds());
        entity.setDeleteUserIds(request.getDeleteUserIds());
        entity.setImportDeptIds(request.getImportDeptIds());
        entity.setImportUserIds(request.getImportUserIds());
        entity.setClaimDeptIds(request.getClaimDeptIds());
        entity.setClaimUserIds(request.getClaimUserIds());
        entity.setEditRoleIds(request.getEditRoleIds());
        entity.setDeleteRoleIds(request.getDeleteRoleIds());
        entity.setImportRoleIds(request.getImportRoleIds());
        entity.setClaimRoleIds(request.getClaimRoleIds());
        entity.setSortOrder(request.getSortOrder());
        entity.setStatus(request.getStatus());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        entity.setRegionNames(request.getRegionNames());
        entity.setViewRoleNames(request.getViewRoleNames());
        entity.setVisibleNames(request.getVisibleNames());
        entity.setEditNames(request.getEditNames());
        entity.setDeleteNames(request.getDeleteNames());
        entity.setImportNames(request.getImportNames());
        entity.setClaimNames(request.getClaimNames());
        return entity;
    }

    public static SeaConfigResponse toResponse(BizSeaConfig config) {
        if (config == null) {
            return null;
        }
        SeaConfigResponse response = new SeaConfigResponse();
        response.setId(config.getId());
        response.setPoolName(config.getPoolName());
        response.setRegionIds(config.getRegionIds());
        response.setViewRoleIds(config.getViewRoleIds());
        response.setVisibleDeptIds(config.getVisibleDeptIds());
        response.setVisibleUserIds(config.getVisibleUserIds());
        response.setEditDeptIds(config.getEditDeptIds());
        response.setEditUserIds(config.getEditUserIds());
        response.setDeleteDeptIds(config.getDeleteDeptIds());
        response.setDeleteUserIds(config.getDeleteUserIds());
        response.setImportDeptIds(config.getImportDeptIds());
        response.setImportUserIds(config.getImportUserIds());
        response.setClaimDeptIds(config.getClaimDeptIds());
        response.setClaimUserIds(config.getClaimUserIds());
        response.setEditRoleIds(config.getEditRoleIds());
        response.setDeleteRoleIds(config.getDeleteRoleIds());
        response.setImportRoleIds(config.getImportRoleIds());
        response.setClaimRoleIds(config.getClaimRoleIds());
        response.setSortOrder(config.getSortOrder());
        response.setStatus(config.getStatus());
        response.setCreatedAt(config.getCreatedAt());
        response.setUpdatedAt(config.getUpdatedAt());
        response.setRegionNames(config.getRegionNames());
        response.setViewRoleNames(config.getViewRoleNames());
        response.setVisibleNames(config.getVisibleNames());
        response.setEditNames(config.getEditNames());
        response.setDeleteNames(config.getDeleteNames());
        response.setImportNames(config.getImportNames());
        response.setClaimNames(config.getClaimNames());
        return response;
    }

    public static SeaPoolResponse toResponse(BizSeaPool pool) {
        if (pool == null) {
            return null;
        }
        SeaPoolResponse response = new SeaPoolResponse();
        response.setId(pool.getId());
        response.setCustomerId(pool.getCustomerId());
        response.setPoolId(pool.getPoolId());
        response.setOriginalOwnerId(pool.getOriginalOwnerId());
        response.setEnterReason(pool.getEnterReason());
        response.setEnterDate(pool.getEnterDate());
        response.setClaimUserId(pool.getClaimUserId());
        response.setClaimDate(pool.getClaimDate());
        response.setStatus(pool.getStatus());
        response.setCreatedAt(pool.getCreatedAt());
        response.setUpdatedAt(pool.getUpdatedAt());
        response.setCustomerName(pool.getCustomerName());
        response.setCustomerCode(pool.getCustomerCode());
        response.setIndustry(pool.getIndustry());
        response.setOriginalOwnerName(pool.getOriginalOwnerName());
        response.setRegion(pool.getRegion());
        response.setPoolName(pool.getPoolName());
        response.setCanEdit(pool.getCanEdit());
        response.setCanDelete(pool.getCanDelete());
        response.setCanClaim(pool.getCanClaim());
        return response;
    }

    public static List<SeaConfigResponse> toResponses(List<BizSeaConfig> configs) {
        if (configs == null) {
            return null;
        }
        return configs.stream().map(SeaFacade::toResponse).toList();
    }
}
