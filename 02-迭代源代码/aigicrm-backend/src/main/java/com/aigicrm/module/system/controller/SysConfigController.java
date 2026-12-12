package com.aigicrm.module.system.controller;

import com.aigicrm.common.Result;
import com.aigicrm.common.annotation.ActionGuard;
import com.aigicrm.module.file.service.FileService;
import com.aigicrm.module.system.dto.SysConfigRequest;
import com.aigicrm.module.system.dto.SysConfigResponse;
import com.aigicrm.module.system.service.SysConfigFacade;
import com.aigicrm.module.system.service.SysConfigService;
import com.aigicrm.module.system.service.ZodiacNameResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.Resource;
import org.springframework.core.io.UrlResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/system/configs")
@RequiredArgsConstructor
public class SysConfigController {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_SYSTEM_LOGO = "system.logo";
    private static final String LIT_API_FILE_DOWNLOAD = "/api/file/download/";
    private static final String LIT_SYSTEM_NAME = "system.name";
    private static final String LIT_SYSTEM_SUBTITLE = "system.subtitle";
    /** 【FABUSHI-DELTA-20261212 R7c · D12】算生肖用哪一天：按上海时区取，不看服务器设的是哪个时区 */
    private static final java.time.ZoneId ZONE_SHANGHAI = java.time.ZoneId.of("Asia/Shanghai");


    private final SysConfigService configService;
    private final FileService fileService;
    private final SysConfigFacade configFacade;

    @Value("${file.upload-dir:./uploads}")
    private String uploadDir;

    @GetMapping
    @PreAuthorize("hasAuthority('system:config:view')")
    public Result<List<SysConfigResponse>> list() {
        return Result.ok(configFacade.list());
    }

    @PutMapping
    @PreAuthorize("hasAuthority('system:config:edit')")
    @ActionGuard(ActionGuard.EDIT)
    public Result<Void> batchUpdate(@RequestBody List<SysConfigRequest> configs) {
        configFacade.batchUpdate(configs, uploadDir);
        return Result.ok();
    }

    @GetMapping("/public")
    public Result<Map<String, String>> publicConfig() {
        Map<String, String> stored = configFacade.storedValues();
        Map<String, String> result = new HashMap<>();
        result.put(LIT_SYSTEM_NAME, "AIGICRM");
        result.put(LIT_SYSTEM_SUBTITLE, "市场资源管理系统");
        // 匿名可读的公开配置:登录页品牌 + 客户保护/提醒/调整/开票超期(前端列表展示与状态判断依赖)
        java.util.Set<String> publicKeys = java.util.Set.of(
                LIT_SYSTEM_NAME, LIT_SYSTEM_LOGO, LIT_SYSTEM_SUBTITLE,
                "customer.protection.days", "customer.warning.days", "customer.adjust.days",
                "invoice.overdue.days", "onboarding.completed");
        for (Map.Entry<String, String> config : stored.entrySet()) {
            if (publicKeys.contains(config.getKey())) {
                result.put(config.getKey(), config.getValue());
            }
        }
        // 【FABUSHI-DELTA-20261212 R7c · D12】系统名称里可以写「{生肖}」：读的时候按上海时区的当天换成当年的生肖，
        // 每年公历 1 月 1 日自己换。存的是普通名字时原样返回（PC 的登录页、侧边栏、标签页标题都从这里取名称）
        LocalDate today = LocalDate.now(ZONE_SHANGHAI);
        result.put(LIT_SYSTEM_NAME, withZodiac(result.get(LIT_SYSTEM_NAME), today));
        result.put(LIT_SYSTEM_SUBTITLE, withZodiac(result.get(LIT_SYSTEM_SUBTITLE), today));
        return Result.ok(result);
    }

    /** 把名称里的「{生肖}」按给的日期换成生肖。包内可见是给用例直接钉的；这个控制器不加公开方法——
     *  公开方法名被 src/test/resources/controller-shape/controller-methods.txt 冻结着 */
    String withZodiac(String text, LocalDate today) {
        return ZodiacNameResolver.resolve(text, today);
    }

    /**
     * 【S1452 2026-11-23】原签名 {@code ResponseEntity<?>}：分支分别返回 byte[]（透明占位图）
     * 与 Resource（本地 logo），两种泛型实参不兼容，只能靠通配符。改为统一收敛到
     * {@code ResponseEntity<Resource>}——占位图用 {@link ByteArrayResource} 包一层，
     * 302 分支 body 为空靠 build() 推断。这样类型是闭合的，也不影响 Content-Type（显式设置）。
     */
    @GetMapping("/logo")
    public ResponseEntity<Resource> logo() {
        try {
            String logoUrl = configService.getValue(LIT_SYSTEM_LOGO);
            if (logoUrl == null || logoUrl.isBlank()) {
                return transparentSvg();
            }
            if (logoUrl.startsWith(LIT_API_FILE_DOWNLOAD)) {
                String fileKey = logoUrl.substring(LIT_API_FILE_DOWNLOAD.length());
                // 安全(REV-20260802-01): 只允许 public/ 前缀 + 路径包含校验, 防止路径穿越与私密文件匿名泄露
                if (!fileKey.startsWith("public/")) {
                    return transparentSvg();
                }
                Path uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
                Path filePath = uploadRoot.resolve(fileKey).normalize();
                if (!filePath.startsWith(uploadRoot)) {
                    return transparentSvg();
                }
                // 【P0 2026-10-17 路径穿越】归一化后必须重新校验相对路径首段为 public：
                // 旧实现只在前缀检查后 normalize，"public/../private/x" 可绕过并匿名读取私密文件。
                Path relative = uploadRoot.relativize(filePath);
                if (relative.getNameCount() == 0 || !"public".equals(relative.getName(0).toString())) {
                    return transparentSvg();
                }
                Resource resource = new UrlResource(filePath.toUri());
                if (resource.exists()) {
                    return ResponseEntity.ok()
                            .header(HttpHeaders.CONTENT_TYPE, "image/png")
                            .header(HttpHeaders.CACHE_CONTROL, "no-cache")
                            .body(resource);
                }
                String ossUrl = fileService.getOssUrlByKey(fileKey);
                if (ossUrl != null) {
                    return ResponseEntity.status(302)
                            .header(HttpHeaders.LOCATION, ossUrl)
                            .build();
                }
                return transparentSvg();
            }
            return ResponseEntity.status(302)
                    .header(HttpHeaders.LOCATION, logoUrl)
                    .build();
        } catch (Exception e) {
            return transparentSvg();
        }
    }

    private ResponseEntity<Resource> transparentSvg() {
        byte[] svg = "<svg xmlns=\"http://www.w3.org/2000/svg\" width=\"1\" height=\"1\"/>".getBytes(StandardCharsets.UTF_8);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_TYPE, "image/svg+xml")
                .body(new org.springframework.core.io.ByteArrayResource(svg));
    }
}
