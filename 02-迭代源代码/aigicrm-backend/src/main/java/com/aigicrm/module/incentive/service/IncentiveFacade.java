package com.aigicrm.module.incentive.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.incentive.dto.IncentiveCategoryRequest;
import com.aigicrm.module.incentive.dto.IncentiveCategoryResponse;
import com.aigicrm.module.incentive.dto.IncentiveRecordRequest;
import com.aigicrm.module.incentive.dto.IncentiveRecordResponse;
import com.aigicrm.module.incentive.entity.BizIncentiveCategory;
import com.aigicrm.module.incentive.entity.BizIncentiveRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Objects;

/**
 * 激励控制器的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批）。控制器碰实体的几处在这里换成 Request / Response：
 * 类别树和记录列表的出参，类别和记录的新建、编辑的入参；原来控制器里落在新建类别上的那一道校验逐字搬到这里；
 * 再替控制器读出一条记录（转成出参），给它判「是不是本人的记录」用。
 * 归属判定本身、两个 403、权限码都还在控制器里，一行没动。原来的 {@link IncentiveService} 不动；
 * 其余接口（学分榜、排行、按客户分组的记录、统计、标记已读、移除佐证、删除）本来就不碰实体，照旧直接问服务。
 */
@Service
@RequiredArgsConstructor
public class IncentiveFacade {

    private final IncentiveService incentiveService;

    public List<IncentiveCategoryResponse> getCategoryTree() {
        return toCategoryResponses(incentiveService.getCategoryTree());
    }

    public void createCategory(IncentiveCategoryRequest category) {
        // 【六层验收 2026-11-08】空body 500 修复：空对象缺名直达 DB NOT NULL 报 500，前置 400
        if (category == null || category.getCategoryName() == null || category.getCategoryName().isBlank()) {
            throw new BusinessException(400, "类别名称不能为空");
        }
        incentiveService.createCategory(toEntity(category));
    }

    /** 编号取路径上的那一个，其余取请求体的 */
    public void updateCategory(Long id, IncentiveCategoryRequest category) {
        BizIncentiveCategory entity = Objects.requireNonNull(toEntity(category));
        entity.setId(id);
        incentiveService.updateCategory(entity);
    }

    public List<IncentiveRecordResponse> getRecords(Long userId, String period, Long parentCategoryId, Long customerId) {
        return toRecordResponses(incentiveService.getRecords(userId, period, parentCategoryId, customerId));
    }

    public void addRecord(IncentiveRecordRequest request) {
        incentiveService.addRecord(toEntity(request));
    }

    public void updateRecord(Long id, IncentiveRecordRequest request) {
        incentiveService.updateRecord(id, toEntity(request));
    }

    /** 一条记录（转成出参）；记录不存在时是 null。控制器判「是不是本人的记录」用它 */
    public IncentiveRecordResponse recordById(Long id) {
        return toResponse(incentiveService.getRecordById(id));
    }

    /** 下面六个是转换。null 进 null 出；公开静态，钉直接调它们 */
    public static BizIncentiveCategory toEntity(IncentiveCategoryRequest request) {
        if (request == null) {
            return null;
        }
        BizIncentiveCategory entity = new BizIncentiveCategory();
        entity.setId(request.getId());
        entity.setParentId(request.getParentId());
        entity.setCategoryName(request.getCategoryName());
        entity.setCategoryCode(request.getCategoryCode());
        entity.setScore(request.getScore());
        entity.setSortOrder(request.getSortOrder());
        entity.setStatus(request.getStatus());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        if (request.getChildren() != null) {
            entity.setChildren(request.getChildren().stream().map(IncentiveFacade::toEntity).toList());
        }
        entity.setRecordCount(request.getRecordCount());
        return entity;
    }

    public static IncentiveCategoryResponse toResponse(BizIncentiveCategory category) {
        if (category == null) {
            return null;
        }
        IncentiveCategoryResponse response = new IncentiveCategoryResponse();
        response.setId(category.getId());
        response.setParentId(category.getParentId());
        response.setCategoryName(category.getCategoryName());
        response.setCategoryCode(category.getCategoryCode());
        response.setScore(category.getScore());
        response.setSortOrder(category.getSortOrder());
        response.setStatus(category.getStatus());
        response.setCreatedAt(category.getCreatedAt());
        response.setUpdatedAt(category.getUpdatedAt());
        response.setChildren(toCategoryResponses(category.getChildren()));
        response.setRecordCount(category.getRecordCount());
        return response;
    }

    public static List<IncentiveCategoryResponse> toCategoryResponses(List<BizIncentiveCategory> categories) {
        if (categories == null) {
            return null;
        }
        return categories.stream().map(IncentiveFacade::toResponse).toList();
    }

    public static BizIncentiveRecord toEntity(IncentiveRecordRequest request) {
        if (request == null) {
            return null;
        }
        BizIncentiveRecord entity = new BizIncentiveRecord();
        entity.setId(request.getId());
        entity.setUserId(request.getUserId());
        entity.setCategoryId(request.getCategoryId());
        entity.setCustomerId(request.getCustomerId());
        entity.setPeriod(request.getPeriod());
        entity.setIndustry(request.getIndustry());
        entity.setRelatedProducts(request.getRelatedProducts());
        entity.setSpecificProduct(request.getSpecificProduct());
        entity.setFileId(request.getFileId());
        entity.setPreInstallQuestion(request.getPreInstallQuestion());
        entity.setFilePreId(request.getFilePreId());
        entity.setFileMidId(request.getFileMidId());
        entity.setFilePostId(request.getFilePostId());
        entity.setFileTrackId(request.getFileTrackId());
        entity.setRemark(request.getRemark());
        entity.setScore(request.getScore());
        entity.setShared(request.getShared());
        entity.setStatus(request.getStatus());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setUpdatedAt(request.getUpdatedAt());
        entity.setUpdatedBy(request.getUpdatedBy());
        entity.setDeleted(request.getDeleted());
        entity.setDeletedAt(request.getDeletedAt());
        entity.setDeletedBy(request.getDeletedBy());
        entity.setDeletedReason(request.getDeletedReason());
        entity.setUserName(request.getUserName());
        entity.setUpdatedByName(request.getUpdatedByName());
        entity.setCategoryName(request.getCategoryName());
        entity.setFileName(request.getFileName());
        entity.setCustomerName(request.getCustomerName());
        entity.setFilePreName(request.getFilePreName());
        entity.setFileMidName(request.getFileMidName());
        entity.setFilePostName(request.getFilePostName());
        entity.setFileTrackName(request.getFileTrackName());
        entity.setLastInvoiceDate(request.getLastInvoiceDate());
        entity.setOverdueDays(request.getOverdueDays());
        entity.setUnread(request.getUnread());
        entity.setFileAccess(request.getFileAccess());
        return entity;
    }

    public static IncentiveRecordResponse toResponse(BizIncentiveRecord item) {
        if (item == null) {
            return null;
        }
        IncentiveRecordResponse response = new IncentiveRecordResponse();
        response.setId(item.getId());
        response.setUserId(item.getUserId());
        response.setCategoryId(item.getCategoryId());
        response.setCustomerId(item.getCustomerId());
        response.setPeriod(item.getPeriod());
        response.setIndustry(item.getIndustry());
        response.setRelatedProducts(item.getRelatedProducts());
        response.setSpecificProduct(item.getSpecificProduct());
        response.setFileId(item.getFileId());
        response.setPreInstallQuestion(item.getPreInstallQuestion());
        response.setFilePreId(item.getFilePreId());
        response.setFileMidId(item.getFileMidId());
        response.setFilePostId(item.getFilePostId());
        response.setFileTrackId(item.getFileTrackId());
        response.setRemark(item.getRemark());
        response.setScore(item.getScore());
        response.setShared(item.getShared());
        response.setStatus(item.getStatus());
        response.setCreatedAt(item.getCreatedAt());
        response.setUpdatedAt(item.getUpdatedAt());
        response.setUpdatedBy(item.getUpdatedBy());
        response.setDeleted(item.getDeleted());
        response.setDeletedAt(item.getDeletedAt());
        response.setDeletedBy(item.getDeletedBy());
        response.setDeletedReason(item.getDeletedReason());
        response.setUserName(item.getUserName());
        response.setUpdatedByName(item.getUpdatedByName());
        response.setCategoryName(item.getCategoryName());
        response.setFileName(item.getFileName());
        response.setCustomerName(item.getCustomerName());
        response.setFilePreName(item.getFilePreName());
        response.setFileMidName(item.getFileMidName());
        response.setFilePostName(item.getFilePostName());
        response.setFileTrackName(item.getFileTrackName());
        response.setLastInvoiceDate(item.getLastInvoiceDate());
        response.setOverdueDays(item.getOverdueDays());
        response.setUnread(item.getUnread());
        response.setFileAccess(item.getFileAccess());
        return response;
    }

    public static List<IncentiveRecordResponse> toRecordResponses(List<BizIncentiveRecord> items) {
        if (items == null) {
            return null;
        }
        return items.stream().map(IncentiveFacade::toResponse).toList();
    }
}
