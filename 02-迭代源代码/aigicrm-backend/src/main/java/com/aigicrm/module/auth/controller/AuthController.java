package com.aigicrm.module.auth.controller;

import com.aigicrm.common.BusinessException;
import com.aigicrm.common.Result;
import com.aigicrm.common.util.AuthHeaders;
import com.aigicrm.common.util.ClientIpUtils;
import com.aigicrm.module.auth.dto.*;
import com.aigicrm.module.auth.service.AuthService;
import com.aigicrm.module.system.service.SysLogService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    /** 【2026-12-09 分层收口】登录日志的拼行与写库原在控制器里直接查 Mapper，已原样搬进 SysLogService */
    private final SysLogService logService;
    private final com.aigicrm.security.SecurityAuditService securityAudit;

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest) {
        // 客户端 IP 只取可信源（防伪造头绕过限流），限流与审计日志同源
        String ip = ClientIpUtils.getClientIp(httpRequest);
        LoginResponse resp = authService.login(request, ip);
        // 登录日志尽力而为：写不进去不影响登录主流程（在 SysLogService.recordLogin 里兜住）
        logService.recordLogin(request.getUsername(), ip, httpRequest.getHeader("User-Agent"));
        return Result.ok(resp);
    }

    @GetMapping("/info")
    public Result<UserInfoResponse> getUserInfo() {
        return Result.ok(authService.getUserInfo());
    }

    /** 【P4.3 2026-11-27】轻量权限版本轮询：WS 不可用时双端 1s 兜底（不返回权限本体）。 */
    @GetMapping("/perm-epoch")
    public Result<Long> permEpoch() {
        return Result.ok(authService.currentPermEpoch());
    }

    @PostMapping("/logout")
    public Result<Void> logout(HttpServletRequest httpRequest) {
        // 【安全 2026-08-10 M2】拉黑当前 token(按 jti)——注销即失效, 防被盗 token 复用
        String token = AuthHeaders.bearerTokenOf(httpRequest);
        if (token != null) {
            authService.logout(token);
        }
        return Result.ok();
    }

    /** 【P4.3 2026-11-27】实时权限 WebSocket 握手票：主 JWT 换 60s scope=ws 一次性票。 */
    @GetMapping("/ws-ticket")
    public Result<java.util.Map<String, Object>> wsTicket(HttpServletRequest httpRequest) {
        String token = AuthHeaders.bearerTokenOf(httpRequest);
        return Result.ok(authService.issueWsTicket(token));
    }

    /** 【批④ 2026-08-10 多集团会话】切换当前集团(校验归属 → 重签 JWT) */
    @PostMapping("/switch-group")
    public Result<LoginResponse> switchGroup(@RequestBody java.util.Map<String, Object> body,
                                             HttpServletRequest httpRequest) {
        Object gid = body.get("groupId");
        Long groupId = gid == null ? null : Long.parseLong(String.valueOf(gid));
        String token = AuthHeaders.bearerTokenOf(httpRequest);
        return Result.ok(authService.switchGroup(token, groupId));
    }

    // ── 忘记密码 ──

    @PostMapping("/forgot-password/lookup")
    public Result<ForgotPasswordLookupResponse> forgotPasswordLookup(
            @Valid @RequestBody ForgotPasswordLookupRequest request, HttpServletRequest httpRequest) {
        String clientIp = ClientIpUtils.getClientIp(httpRequest);
        // 【BS-A09】匿名链路探测留痕+阈值告警(中性化后枚举攻击唯一可见痕迹);先审计后限流——被限流的请求也是信号
        securityAudit.anonymousProbe("pwd_lookup", request.getUsername(), clientIp);
        // 【安全 2026-08-08 匿名枚举防护】IP 60s 限流，只取可信代理后的真实 IP
        if (authService.lookupRateLimited(clientIp)) {
            throw new BusinessException(429, "操作太频繁，请稍后再试");
        }
        return Result.ok(authService.lookupUser(request.getUsername()));
    }

    @PostMapping("/forgot-password/send-code")
    public Result<Void> forgotPasswordSendCode(
            @Valid @RequestBody ForgotPasswordSendCodeRequest request, HttpServletRequest httpRequest) {
        // 【安全 2026-08-10 M4】传可信 IP 做发码限流(防枚举驱动短信轰炸)
        authService.sendResetCode(request, ClientIpUtils.getClientIp(httpRequest));
        return Result.ok();
    }

    @PostMapping("/forgot-password/reset")
    public Result<Void> forgotPasswordReset(
            @Valid @RequestBody ForgotPasswordResetRequest request) {
        authService.resetPassword(request);
        return Result.ok();
    }
}
