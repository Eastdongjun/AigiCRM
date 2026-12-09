package com.aigicrm.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.aigicrm.module.system.entity.SysLog;
import com.aigicrm.module.system.mapper.SysLogMapper;
import com.aigicrm.security.SecurityUtils;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SysLogService {

    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_UNKNOWN = "Unknown";
    private static final String LIT_CHROME = "Chrome";

    private final SysLogMapper logMapper;
    private final com.aigicrm.common.scope.OrgScopeResolver scopeResolver;

    public IPage<SysLog> page(int current, int size, String module, String username,
                              String startDate, String endDate, String keyword) {
        LambdaQueryWrapper<SysLog> wrapper = buildBase(module, startDate, endDate);
        if (username != null && !username.isEmpty()) {
            wrapper.like(SysLog::getUsername, username);
        }
        if (keyword != null && !keyword.isEmpty()) {
            wrapper.and(w -> w.like(SysLog::getUsername, keyword)
                    .or().like(SysLog::getDetail, keyword));
        }
        // 【LIST-ORDER-TIEBREAK 2026-12-08】排序键必须唯一：批量操作同一秒写多条日志，只按时间排翻页会漏行
        wrapper.orderByDesc(SysLog::getCreatedAt).orderByDesc(SysLog::getId);
        return logMapper.selectPage(new Page<>(current, size), wrapper);
    }

    /** 按模块统计日志数量（含日期过滤） */
    public java.util.Map<String, Long> countByModule(String startDate, String endDate) {
        java.util.Map<String, Long> counts = new java.util.LinkedHashMap<>();
        counts.put("全部", logMapper.selectCount(buildBase(null, startDate, endDate)));
        for (String m : new String[]{"客户", "登录", "文件", "人员", "系统"}) {
            counts.put(m, logMapper.selectCount(buildBase(m, startDate, endDate)));
        }
        return counts;
    }

    private LambdaQueryWrapper<SysLog> buildBase(String module, String startDate, String endDate) {
        LambdaQueryWrapper<SysLog> w = new LambdaQueryWrapper<>();
        // 数据范围（与业务模块一致，含子部门递归）：admin 全量；
        // 非管理员 = Resolver 可见用户集合（self 仅自己 / dept 本部门及子部门 / region 大区 / team 本人及下级 / all 全量）
        {
            // 【2026-09-19 接入权限矩阵】(system,view) 显式配置优先，未配置回退角色数据范围
            // 【GPT三轮 ACL-P1-001 2026-09-22】sys_log 无 tenant_id 不走租户拦截器, null(all) 须集团收口——
            // 旧代码此处 null 分支为空操作, "本集团全部"注释从未成立, 实际放行全平台日志
            java.util.List<Long> uids = scopeResolver.resolveModuleUsersWithinGroup(SecurityUtils.getCurrentUser(), "system");
            if (uids == null) {
                // 仅 admin 会到达此处(WithinGroup 已保证非 admin 不返回 null)
            } else if (uids.isEmpty()) {
                w.eq(SysLog::getUserId, Long.MIN_VALUE); // 空集
            } else {
                w.in(SysLog::getUserId, uids);
            }
        }
        if (module != null && !module.isEmpty()) w.eq(SysLog::getModule, module);
        if (startDate != null && !startDate.isEmpty())
            w.ge(SysLog::getCreatedAt, java.time.LocalDate.parse(startDate).atStartOfDay());
        if (endDate != null && !endDate.isEmpty())
            w.lt(SysLog::getCreatedAt, java.time.LocalDate.parse(endDate).plusDays(1).atStartOfDay());
        return w;
    }

    public void log(String module, String action, String targetType, Long targetId, String detail, HttpServletRequest request) {
        SysLog log = new SysLog();
        log.setUserId(SecurityUtils.getCurrentUserId());
        log.setUsername(SecurityUtils.getCurrentUsername());
        log.setModule(module);
        log.setAction(action);
        log.setTargetType(targetType);
        log.setTargetId(targetId);
        log.setDetail(detail);
        if (request != null) {
            log.setIp(getClientIp(request));
        }
        logMapper.insert(log);
    }

    /**
     * 【2026-12-09 分层收口】登录日志。原先在 AuthController 里直接拼 SysLog 写库，原样搬到这儿：
     * 记下登录名、浏览器与系统、可信 IP。尽力而为——写不进去不影响登录主流程，异常在这里吞掉。
     * 登录时还没有登录态，所以不记操作人编号（与搬之前相同）。
     */
    public void recordLogin(String username, String clientIp, String userAgent) {
        try {
            SysLog log = new SysLog();
            log.setUsername(username);
            log.setModule("登录");
            log.setAction("登录");
            log.setDetail(parseUserAgent(userAgent));
            log.setIp(clientIp);
            logMapper.insert(log);
        } catch (Exception ignored) {
            // 尽力而为:登录审计日志落库失败不影响登录主流程
        }
    }

    private String parseUserAgent(String ua) {
        if (ua == null) return LIT_UNKNOWN;
        String browser = LIT_UNKNOWN;
        String os = LIT_UNKNOWN;
        if (ua.contains(LIT_CHROME) && !ua.contains("Edg")) browser = LIT_CHROME;
        else if (ua.contains("Edg")) browser = "Edge";
        else if (ua.contains("Firefox")) browser = "Firefox";
        else if (ua.contains("Safari") && !ua.contains(LIT_CHROME)) browser = "Safari";
        if (ua.contains("Windows")) os = "Windows";
        else if (ua.contains("Mac OS")) os = "macOS";
        else if (ua.contains("Linux")) os = "Linux";
        else if (ua.contains("Android")) os = "Android";
        else if (ua.contains("iPhone") || ua.contains("iOS")) os = "iOS";
        return browser + " / " + os;
    }

    private String getClientIp(HttpServletRequest request) {
        // M2: 统一走可信代理校验，避免直信 X-Forwarded-For 导致审计 IP 可伪造（与登录限流 ClientIpUtils 同源）
        return com.aigicrm.common.util.ClientIpUtils.getClientIp(request);
    }
}
