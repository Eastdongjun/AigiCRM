package com.aigicrm.module.system.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.customer.service.CustomerService;
import com.aigicrm.module.system.dto.SysConfigRequest;
import com.aigicrm.module.system.dto.SysConfigResponse;
import com.aigicrm.module.system.entity.SysConfig;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * 系统配置接口的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 入参、出参和实体之间做转换，原来控制器里落在实体上的那点校验（改 logo 要管理员且只能指到 public 下的文件、
 * 核心客户双门槛）原样搬到这里，让控制器不直接用实体。原来的 {@link SysConfigService} 不动。
 *
 * <p>上传目录由控制器传进来（logo 的路径校验要用）：门面自己不读配置，拿什么就用什么。</p>
 */
@Service
@RequiredArgsConstructor
public class SysConfigFacade {

    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_SYSTEM_LOGO = "system.logo";
    private static final String LIT_API_FILE_DOWNLOAD = "/api/file/download/";

    /** 系统 Logo 唯一允许的保存形式：本系统公共文件下载地址 */
    private static final String PUBLIC_DOWNLOAD_PREFIX = "/api/file/download/public/";

    private final SysConfigService configService;
    // 【2026-11-03 门槛配置化】双门槛保存变化后触发全量刷新核心标签(CustomerService 只依赖 SysConfigService, 无循环)
    private final CustomerService customerService;

    /** 【2026-11-03 用户令门槛配置化】核心客户判定双门槛键(万元): minor=争核心, major=真核心 */
    private static final String CORE_MINOR_WAN_KEY = CustomerService.CORE_MINOR_WAN_KEY;
    private static final String CORE_MAJOR_WAN_KEY = CustomerService.CORE_MAJOR_WAN_KEY;

    public List<SysConfigResponse> list() {
        return toResponses(configService.list());
    }

    /** 库里全部配置的「键 → 值」，按服务给的顺序；同一个键出现多次时后一个盖过前一个 */
    public Map<String, String> storedValues() {
        Map<String, String> values = new LinkedHashMap<>();
        for (SysConfig config : configService.list()) {
            values.put(config.getConfigKey(), config.getConfigValue());
        }
        return values;
    }

    /** 整表保存。uploadDir 是上传目录（logo 的路径校验要用） */
    public void batchUpdate(List<SysConfigRequest> configs, String uploadDir) {
        List<SysConfigRequest> safeConfigs = configs == null ? List.of() : configs;
        validateLogoConfigs(safeConfigs, uploadDir);
        // 【2026-11-03 门槛配置化】保存前校验双门槛取值; 保存后若数值真实变化(前端会整表回传未改的键),
        // 才全量刷新客户核心标签——未动门槛的常规保存不触发重算
        String oldMinor = configService.getValue(CORE_MINOR_WAN_KEY);
        String oldMajor = configService.getValue(CORE_MAJOR_WAN_KEY);
        BigDecimal[] newThresholds = validateCoreThresholdConfigs(safeConfigs);
        configService.batchUpdate(toEntities(safeConfigs));
        if (newThresholds.length == 2 && (decimalValueChanged(oldMinor, newThresholds[0])
                || decimalValueChanged(oldMajor, newThresholds[1]))) {
            customerService.recalculateAllCoreStatuses();
        }
    }

    /** 旧值(库中字符串)与新值(已解析)数值比较; 旧值缺失/不可解析视为有变化(补齐即刷新) */
    private boolean decimalValueChanged(String oldValue, BigDecimal newValue) {
        if (oldValue == null || oldValue.isBlank()) return true;
        try {
            return new BigDecimal(oldValue.trim()).compareTo(newValue) != 0;
        } catch (NumberFormatException e) {
            return true;
        }
    }

    /**
     * 【2026-11-03 用户令"输入数字判断核心, 改后自动刷新"】核心客户双门槛校验(照 validateLogoConfigs 模式):
     * 前端"保存全部配置"会回传未修改的键, 只校验请求里实际出现的两键; 返回解析后的 [minor, major]
     * (两键都未出现返回空数组); 非法取值直接 400, 不让脏门槛落库。
     */
    private BigDecimal[] validateCoreThresholdConfigs(List<SysConfigRequest> configs) {
        BigDecimal minor = null;
        BigDecimal major = null;
        for (SysConfigRequest c : configs) {
            if (c == null) continue;
            if (CORE_MINOR_WAN_KEY.equals(c.getConfigKey())) minor = parseCoreThreshold(c, "争核心门槛");
            else if (CORE_MAJOR_WAN_KEY.equals(c.getConfigKey())) major = parseCoreThreshold(c, "真核心门槛");
        }
        if (minor == null && major == null) return new BigDecimal[0];
        if (minor == null) minor = parseCoreThreshold(configService.getValue(CORE_MINOR_WAN_KEY), "争核心门槛");
        if (major == null) major = parseCoreThreshold(configService.getValue(CORE_MAJOR_WAN_KEY), "真核心门槛");
        if (minor.compareTo(major) > 0) {
            throw new BusinessException(400, "核心客户门槛不合法：争核心门槛(万)不能大于真核心门槛(万)");
        }
        return new BigDecimal[]{minor, major};
    }

    private BigDecimal parseCoreThreshold(SysConfigRequest c, String label) {
        return parseCoreThreshold(c == null ? null : c.getConfigValue(), label);
    }

    private BigDecimal parseCoreThreshold(String value, String label) {
        BigDecimal parsed;
        try {
            parsed = value == null ? null : new BigDecimal(value.trim());
        } catch (NumberFormatException e) {
            throw new BusinessException(400, "核心客户" + label + "需为正数字(万元)");
        }
        if (parsed == null || parsed.signum() <= 0 || parsed.compareTo(new BigDecimal("1000000")) > 0) {
            throw new BusinessException(400, "核心客户" + label + "需为大于 0 且不超过 1000000 的数字(万元)");
        }
        return parsed;
    }

    /**
     * 【P0 2026-10-17 Logo 安全】system.logo 是匿名可读品牌资源，只能指向本系统 public 下载路由：
     * 1) 仅平台 admin 可修改（与范围配置等高风险配置同口径）；
     * 2) 必须以前缀 /api/file/download/public/ 开头，禁止 .. 穿越；
     * 3) normalize 后相对路径首段必须仍是 public（防 public/../private 前缀绕过）。
     */
    private void validateLogoConfigs(List<SysConfigRequest> configs, String uploadDir) {
        // 前端"保存全部配置"会把未修改的 system.logo 一并回传：只对真实变更做校验/鉴权，
        // 否则非 admin 保存其他设置也会被误拒。
        String currentLogo = configService.getValue(LIT_SYSTEM_LOGO);
        List<String> changedLogoValues = configs.stream()
                .filter(c -> c != null && LIT_SYSTEM_LOGO.equals(c.getConfigKey()))
                .map(SysConfigRequest::getConfigValue)
                .filter(value -> !Objects.equals(currentLogo, value))
                .toList();
        if (changedLogoValues.isEmpty()) return;
        if (!SecurityUtils.isAdmin()) {
            throw new BusinessException(403, "仅系统管理员可修改系统 Logo");
        }
        for (String value : changedLogoValues) {
            validateLogoValue(value, uploadDir);
        }
    }

    private void validateLogoValue(String value, String uploadDir) {
        if (value == null || value.isBlank()) return; // 空值=清除 Logo
        if (!value.startsWith(PUBLIC_DOWNLOAD_PREFIX) || value.contains("..")) {
            throw new BusinessException(400, "Logo 仅支持 /api/file/download/public/ 开头的公共文件地址");
        }
        Path uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path resolved = uploadRoot.resolve(value.substring(LIT_API_FILE_DOWNLOAD.length())).normalize();
        if (!resolved.startsWith(uploadRoot)) {
            throw new BusinessException(400, "Logo 地址必须指向 public 目录下的文件");
        }
        Path relative = uploadRoot.relativize(resolved);
        if (relative.getNameCount() == 0 || !"public".equals(relative.getName(0).toString())) {
            throw new BusinessException(400, "Logo 地址必须指向 public 目录下的文件");
        }
    }

    /** 下面四个是转换。null 进 null 出；公开静态，钉直接调它们 */
    public static SysConfig toEntity(SysConfigRequest request) {
        if (request == null) {
            return null;
        }
        SysConfig entity = new SysConfig();
        entity.setId(request.getId());
        entity.setConfigKey(request.getConfigKey());
        entity.setConfigValue(request.getConfigValue());
        entity.setDescription(request.getDescription());
        entity.setUpdatedAt(request.getUpdatedAt());
        return entity;
    }

    public static SysConfigResponse toResponse(SysConfig config) {
        if (config == null) {
            return null;
        }
        SysConfigResponse response = new SysConfigResponse();
        response.setId(config.getId());
        response.setConfigKey(config.getConfigKey());
        response.setConfigValue(config.getConfigValue());
        response.setDescription(config.getDescription());
        response.setUpdatedAt(config.getUpdatedAt());
        return response;
    }

    public static List<SysConfig> toEntities(List<SysConfigRequest> requests) {
        if (requests == null) {
            return null;
        }
        return requests.stream().map(SysConfigFacade::toEntity).toList();
    }

    public static List<SysConfigResponse> toResponses(List<SysConfig> configs) {
        if (configs == null) {
            return null;
        }
        return configs.stream().map(SysConfigFacade::toResponse).toList();
    }
}
