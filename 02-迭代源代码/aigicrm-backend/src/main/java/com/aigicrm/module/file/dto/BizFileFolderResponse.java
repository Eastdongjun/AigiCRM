package com.aigicrm.module.file.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 文件夹树接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）。
 * 字段与 {@code BizFileFolder} 逐个同名同类型（子文件夹那一栏换成这个类自己；不入库的文件数、权限列表也在），
 * 只为让控制器不直接用实体；发出去的 JSON 和原来一样。不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class BizFileFolderResponse {
    private Long id;
    private Long parentId;
    private String folderName;
    private String folderType;
    private Long ownerId;
    /** 归属组织快照(建夹时创建人组织节点; 存量公共夹归总部) */
    private Long orgId;
    private Integer sortOrder;
    private Integer downloadable;
    private LocalDateTime createdAt;
    private Integer deleted;
    private LocalDateTime deletedAt;
    private Long deletedBy;
    private List<BizFileFolderResponse> children;
    private Integer fileCount;
    private List<String> perms;
    private List<String> folderActions;
}
