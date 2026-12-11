package com.aigicrm.module.file.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 文件接口的出参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：上传、替换、回滚、分片上传完成、文件列表、「分享给我的」、
 * 按存储键取到的文件。
 * 字段与 {@code BizFile} 逐个同名同类型（不入库的上传人姓名、行级动作集也在），只为让控制器不直接用实体；
 * 发出去的 JSON 和原来一样。不加任何方法：多一个 getter 就会多发一个字段。
 */
@Data
public class BizFileResponse {
    private Long id;
    private Long folderId;
    private String fileName;
    private Long fileSize;
    private String fileType;
    private String ossKey;
    private String ossUrl;
    private String fileScope;
    private Long uploaderId;
    /** 归属组织快照(上传时上传人组织节点, 转岗不漂移) */
    private Long orgId;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Integer version;
    private Long replaceBy;
    private LocalDateTime replacedAt;
    private Integer deleted;
    private LocalDateTime deletedAt;
    private Long deletedBy;
    private String md5;
    private String deletedReason;
    private String deleteSource;
    private String uploaderName;
    private List<String> perms;
}
