package com.aigicrm.module.incentive.entity;

import lombok.Data;

import java.util.List;

/**
 * 【P4.1 2026-11-27】激励文件行级访问信息（非表字段）。
 *
 * <p>仅在 {@code /incentive/customer-records?withFilePerms=true} 时回填：
 * key=biz_file.id，value=该文件对当前用户的 uploaderId + perms（与 /file/list
 * 的 row perms 同源于 FolderPermissionService.permsForFiles）。MP 四项服务页
 * 用它在“⋯”面板按配置显示改名/删除/分享按钮；缺省不返回，旧调用方零变化。</p>
 */
@Data
public class FileRowAccess {
    private Long uploaderId;
    private List<String> perms;
}
