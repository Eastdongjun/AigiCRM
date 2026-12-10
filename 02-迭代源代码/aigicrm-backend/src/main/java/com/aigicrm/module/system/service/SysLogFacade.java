package com.aigicrm.module.system.service;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.aigicrm.module.system.dto.SysLogResponse;
import com.aigicrm.module.system.entity.SysLog;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

/**
 * 操作日志两个接口的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 把 {@link SysLogService} 给的实体转成出参，让控制器不直接用实体。原来的服务不动；这里只做转换。
 */
@Service
@RequiredArgsConstructor
public class SysLogFacade {

    private final SysLogService logService;

    public IPage<SysLogResponse> page(int current, int size, String module, String username,
                                      String startDate, String endDate, String keyword) {
        IPage<SysLog> page = logService.page(current, size, module, username, startDate, endDate, keyword);
        // 就在服务给的那个分页对象上把记录换掉（MyBatis-Plus 自带的 convert）：分页对象本身原样发出去，外面这层的 JSON 不变
        return page == null ? null : page.convert(SysLogFacade::toResponse);
    }

    public Map<String, Long> countByModule(String startDate, String endDate) {
        return logService.countByModule(startDate, endDate);
    }

    /** null 进 null 出。公开静态，钉直接调它 */
    public static SysLogResponse toResponse(SysLog log) {
        if (log == null) {
            return null;
        }
        SysLogResponse response = new SysLogResponse();
        response.setId(log.getId());
        response.setUserId(log.getUserId());
        response.setUsername(log.getUsername());
        response.setModule(log.getModule());
        response.setAction(log.getAction());
        response.setTargetType(log.getTargetType());
        response.setTargetId(log.getTargetId());
        response.setDetail(log.getDetail());
        response.setIp(log.getIp());
        response.setCreatedAt(log.getCreatedAt());
        return response;
    }
}
