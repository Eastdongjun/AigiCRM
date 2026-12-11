package com.aigicrm.module.incentive.dto;

import com.aigicrm.module.incentive.entity.BizIncentiveRecord;
import com.aigicrm.module.incentive.entity.FileRowAccess;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 激励记录上传、编辑接口的入参（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。
 * 字段与 {@code BizIncentiveRecord} 逐个同名同类型，只为让控制器不直接用实体；同一段请求体读进来、转成实体之后的结果和原来一样。
 *
 * <p>实体上有五对不带字段的设值方法（fileIds、filePreIds、fileMidIds、filePostIds、fileTrackIds）：请求体里给的是编号列表，
 * 存成对应字段上那种编号串。这里是同一对方法，读和写都用实体上那一份实现。除此之外不加任何方法：多一个 getter 就会多发一个字段。</p>
 */
@Data
public class IncentiveRecordRequest {
    private Long id;
    private Long userId;
    private Long categoryId;
    private Long customerId;
    private String period;
    private String industry;
    private String relatedProducts;
    private String specificProduct;
    private String fileId;
    private String preInstallQuestion;
    private String filePreId;
    private String fileMidId;
    private String filePostId;
    private String fileTrackId;
    private String remark;
    private Integer score;
    private Integer shared;
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Long updatedBy;
    private Integer deleted;
    private LocalDateTime deletedAt;
    private Long deletedBy;
    private String deletedReason;
    private String userName;
    private String updatedByName;
    private String categoryName;
    private String fileName;
    private String customerName;
    private String filePreName;
    private String fileMidName;
    private String filePostName;
    private String fileTrackName;
    private LocalDate lastInvoiceDate;
    private Long overdueDays;
    private Boolean unread;
    private Map<Long, FileRowAccess> fileAccess;

    public void setFileIds(List<Long> ids) { fileId = BizIncentiveRecord.toJsonArray(ids); }
    public List<Long> getFileIds() { return BizIncentiveRecord.parseJsonArray(fileId); }
    public void setFilePreIds(List<Long> ids) { filePreId = BizIncentiveRecord.toJsonArray(ids); }
    public List<Long> getFilePreIds() { return BizIncentiveRecord.parseJsonArray(filePreId); }
    public void setFileMidIds(List<Long> ids) { fileMidId = BizIncentiveRecord.toJsonArray(ids); }
    public List<Long> getFileMidIds() { return BizIncentiveRecord.parseJsonArray(fileMidId); }
    public void setFilePostIds(List<Long> ids) { filePostId = BizIncentiveRecord.toJsonArray(ids); }
    public List<Long> getFilePostIds() { return BizIncentiveRecord.parseJsonArray(filePostId); }
    public void setFileTrackIds(List<Long> ids) { fileTrackId = BizIncentiveRecord.toJsonArray(ids); }
    public List<Long> getFileTrackIds() { return BizIncentiveRecord.parseJsonArray(fileTrackId); }
}
