package com.aigicrm.architecture.dto;

import java.util.List;

/**
 * 「实体 ↔ Request / Response」的登记簿（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 每清掉一个控制器，就在 {@link #REGISTERED} 里加一行，{@link DtoShapePinTest} 的四枚钉逐行跑。
 * 加一行就把 {@link #AT_LEAST} 加一：它只增不减，免得哪一行被悄悄删掉、钉变成空跑。
 */
public final class DtoPairs {

    /** 已登记的条数下限：自检用的样例 1 行，加已经清掉的控制器 */
    static final int AT_LEAST = 22;

    private static final List<DtoPair> REGISTERED = List.of(
            // 第一行是钉自检用的样例，一直在
            ShapeSamples.correct(),
            // 每清掉一个控制器加一行；类和转换方法都在门面类上，公开静态
            DtoPair.of(com.aigicrm.module.system.entity.SysMenu.class, null,
                    com.aigicrm.module.system.dto.SysMenuResponse.class, null,
                    com.aigicrm.module.system.service.SysMenuFacade::toResponse),
            DtoPair.of(com.aigicrm.module.system.entity.SysLog.class, null,
                    com.aigicrm.module.system.dto.SysLogResponse.class, null,
                    com.aigicrm.module.system.service.SysLogFacade::toResponse),
            DtoPair.of(com.aigicrm.module.system.entity.SysGroup.class,
                    com.aigicrm.module.system.dto.SysGroupRequest.class,
                    com.aigicrm.module.system.dto.SysGroupResponse.class,
                    com.aigicrm.module.system.service.SysGroupFacade::toEntity,
                    com.aigicrm.module.system.service.SysGroupFacade::toResponse),
            DtoPair.of(com.aigicrm.module.approval.entity.BizApprovalConfig.class,
                    com.aigicrm.module.approval.dto.ApprovalConfigRequest.class,
                    com.aigicrm.module.approval.dto.ApprovalConfigResponse.class,
                    com.aigicrm.module.approval.service.ApprovalConfigFacade::toEntity,
                    com.aigicrm.module.approval.service.ApprovalConfigFacade::toResponse),
            DtoPair.of(com.aigicrm.module.system.entity.SysPermissionRule.class,
                    com.aigicrm.module.system.dto.SysPermissionRuleRequest.class,
                    com.aigicrm.module.system.dto.SysPermissionRuleResponse.class,
                    com.aigicrm.module.system.service.SysPermissionRuleFacade::toEntity,
                    com.aigicrm.module.system.service.SysPermissionRuleFacade::toResponse),
            DtoPair.of(com.aigicrm.module.system.entity.SysConfig.class,
                    com.aigicrm.module.system.dto.SysConfigRequest.class,
                    com.aigicrm.module.system.dto.SysConfigResponse.class,
                    com.aigicrm.module.system.service.SysConfigFacade::toEntity,
                    com.aigicrm.module.system.service.SysConfigFacade::toResponse),
            DtoPair.of(com.aigicrm.module.system.entity.SysRole.class,
                    com.aigicrm.module.system.dto.SysRoleRequest.class,
                    com.aigicrm.module.system.dto.SysRoleResponse.class,
                    com.aigicrm.module.system.service.SysRoleFacade::toEntity,
                    com.aigicrm.module.system.service.SysRoleFacade::toResponse),
            DtoPair.of(com.aigicrm.module.system.entity.SysDept.class,
                    com.aigicrm.module.system.dto.SysDeptRequest.class,
                    com.aigicrm.module.system.dto.SysDeptResponse.class,
                    com.aigicrm.module.system.service.SysDeptFacade::toEntity,
                    com.aigicrm.module.system.service.SysDeptFacade::toResponse),
            DtoPair.of(com.aigicrm.module.system.entity.SysPosition.class,
                    com.aigicrm.module.system.dto.SysPositionRequest.class,
                    com.aigicrm.module.system.dto.SysPositionResponse.class,
                    com.aigicrm.module.system.service.SysPositionFacade::toEntity,
                    com.aigicrm.module.system.service.SysPositionFacade::toResponse),
            DtoPair.of(com.aigicrm.module.system.entity.SysDictType.class,
                    com.aigicrm.module.system.dto.SysDictTypeRequest.class,
                    com.aigicrm.module.system.dto.SysDictTypeResponse.class,
                    com.aigicrm.module.system.service.SysDictFacade::toEntity,
                    com.aigicrm.module.system.service.SysDictFacade::toResponse),
            DtoPair.of(com.aigicrm.module.system.entity.SysDictData.class,
                    com.aigicrm.module.system.dto.SysDictDataRequest.class,
                    com.aigicrm.module.system.dto.SysDictDataResponse.class,
                    com.aigicrm.module.system.service.SysDictFacade::toEntity,
                    com.aigicrm.module.system.service.SysDictFacade::toResponse),
            DtoPair.of(com.aigicrm.module.reminder.entity.BizReminder.class, null,
                    com.aigicrm.module.reminder.dto.BizReminderResponse.class, null,
                    com.aigicrm.module.reminder.service.ReminderFacade::toResponse),
            DtoPair.of(com.aigicrm.module.file.entity.BizFile.class, null,
                    com.aigicrm.module.file.dto.BizFileResponse.class, null,
                    com.aigicrm.module.file.service.FileFacade::toResponse),
            DtoPair.of(com.aigicrm.module.file.entity.BizFileFolder.class,
                    com.aigicrm.module.file.dto.BizFileFolderRequest.class,
                    com.aigicrm.module.file.dto.BizFileFolderResponse.class,
                    com.aigicrm.module.file.service.FileFacade::toEntity,
                    com.aigicrm.module.file.service.FileFacade::toResponse),
            // 高风险批（2026-12-12 起）
            DtoPair.of(com.aigicrm.module.score.entity.BizScoreItem.class,
                    com.aigicrm.module.score.dto.ScoreItemRequest.class,
                    com.aigicrm.module.score.dto.ScoreItemResponse.class,
                    com.aigicrm.module.score.service.ScoreFacade::toEntity,
                    com.aigicrm.module.score.service.ScoreFacade::toResponse),
            DtoPair.of(com.aigicrm.module.system.entity.SysUser.class,
                    com.aigicrm.module.system.dto.SysUserRequest.class,
                    com.aigicrm.module.system.dto.SysUserResponse.class,
                    com.aigicrm.module.system.service.SysUserFacade::toEntity,
                    com.aigicrm.module.system.service.SysUserFacade::toResponse),
            DtoPair.of(com.aigicrm.module.approval.entity.BizApproval.class, null,
                    com.aigicrm.module.approval.dto.ApprovalResponse.class, null,
                    com.aigicrm.module.approval.service.ApprovalFacade::toResponse),
            DtoPair.of(com.aigicrm.module.sea.entity.BizSeaPool.class, null,
                    com.aigicrm.module.sea.dto.SeaPoolResponse.class, null,
                    com.aigicrm.module.sea.service.SeaFacade::toResponse),
            DtoPair.of(com.aigicrm.module.sea.entity.BizSeaConfig.class,
                    com.aigicrm.module.sea.dto.SeaConfigRequest.class,
                    com.aigicrm.module.sea.dto.SeaConfigResponse.class,
                    com.aigicrm.module.sea.service.SeaFacade::toEntity,
                    com.aigicrm.module.sea.service.SeaFacade::toResponse),
            DtoPair.of(com.aigicrm.module.incentive.entity.BizIncentiveCategory.class,
                    com.aigicrm.module.incentive.dto.IncentiveCategoryRequest.class,
                    com.aigicrm.module.incentive.dto.IncentiveCategoryResponse.class,
                    com.aigicrm.module.incentive.service.IncentiveFacade::toEntity,
                    com.aigicrm.module.incentive.service.IncentiveFacade::toResponse),
            DtoPair.of(com.aigicrm.module.incentive.entity.BizIncentiveRecord.class,
                    com.aigicrm.module.incentive.dto.IncentiveRecordRequest.class,
                    com.aigicrm.module.incentive.dto.IncentiveRecordResponse.class,
                    com.aigicrm.module.incentive.service.IncentiveFacade::toEntity,
                    com.aigicrm.module.incentive.service.IncentiveFacade::toResponse)
    );

    private DtoPairs() {
    }

    public static List<DtoPair> all() {
        return REGISTERED;
    }
}
