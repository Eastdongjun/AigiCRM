package com.aigicrm.module.reminder.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.module.reminder.dto.BizReminderResponse;
import com.aigicrm.module.reminder.entity.BizReminder;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 提醒列表接口的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 把 {@link ReminderService} 分页给的实体转成出参，让控制器不直接用实体。原来的服务不动；这里只做转换。
 * 其余六个接口本来就不碰实体，控制器照旧直接问服务。
 */
@Service
@RequiredArgsConstructor
public class ReminderFacade {

    private final ReminderService reminderService;

    public IPage<BizReminderResponse> page(int current, int size, String type, String keyword,
                                           Long officeId, Long ownerId, String status, Long deptId) {
        IPage<BizReminder> page = reminderService.page(current, size, type, keyword, officeId, ownerId, status, deptId);
        // 就在服务给的那个分页对象上把记录换掉（MyBatis-Plus 自带的 convert）：分页对象本身原样发出去，外面这层的 JSON 不变
        return page == null ? null : page.convert(ReminderFacade::toResponse);
    }

    /** null 进 null 出。公开静态，钉直接调它 */
    public static BizReminderResponse toResponse(BizReminder reminder) {
        if (reminder == null) {
            return null;
        }
        BizReminderResponse response = new BizReminderResponse();
        response.setId(reminder.getId());
        response.setCustomerId(reminder.getCustomerId());
        response.setReminderType(reminder.getReminderType());
        response.setOwnerId(reminder.getOwnerId());
        response.setOfficeId(reminder.getOfficeId());
        response.setOverdueDays(reminder.getOverdueDays());
        response.setStatus(reminder.getStatus());
        response.setProcessedAt(reminder.getProcessedAt());
        response.setCreatedAt(reminder.getCreatedAt());
        response.setUpdatedAt(reminder.getUpdatedAt());
        response.setDeleted(reminder.getDeleted());
        response.setDeletedAt(reminder.getDeletedAt());
        response.setDeletedBy(reminder.getDeletedBy());
        response.setDeletedReason(reminder.getDeletedReason());
        response.setCustomerName(reminder.getCustomerName());
        response.setOwnerName(reminder.getOwnerName());
        response.setOfficeName(reminder.getOfficeName());
        response.setLastInvoiceDate(reminder.getLastInvoiceDate());
        return response;
    }
}
