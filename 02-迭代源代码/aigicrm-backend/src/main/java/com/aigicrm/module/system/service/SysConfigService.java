package com.aigicrm.module.system.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.aigicrm.module.system.entity.SysConfig;
import com.aigicrm.module.system.mapper.SysConfigMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class SysConfigService {

    private final SysConfigMapper configMapper;
    private final com.aigicrm.module.system.mapper.SysRuleVersionMapper ruleVersionMapper;
    /** 【P4.2 2026-11-27】perm.read.* 切换即失效读模式缓存（ObjectProvider 防依赖环）。 */
    private final org.springframework.beans.factory.ObjectProvider<com.aigicrm.common.auth.AuthorizationService> authorizationServiceProvider;

    public List<SysConfig> list() {
        return configMapper.selectList(new LambdaQueryWrapper<SysConfig>().orderByAsc(SysConfig::getId));
    }

    public String getValue(String key) {
        SysConfig config = configMapper.selectOne(
                new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, key)
        );
        return config != null ? config.getConfigValue() : null;
    }

    /**
     * 布尔配置读取：缺失/空白 → 返回 defaultValue（用于"开关缺失视为默认开启"）。
     * 兼容 "true"/"1"/"on"/"yes" 任一真值写法。
     */
    public boolean getBooleanValue(String key, boolean defaultValue) {
        String v = getValue(key);
        if (v == null || v.isBlank()) return defaultValue;
        return "1".equals(v) || "true".equalsIgnoreCase(v)
                || "on".equalsIgnoreCase(v) || "yes".equalsIgnoreCase(v);
    }

    public void update(SysConfig config) {
        assertConfigWriteAllowed(config.getConfigKey());
        configMapper.updateById(config);
    }

    public void batchUpdate(List<SysConfig> configs) {
        for (SysConfig config : configs) {
            if (config.getConfigKey() != null) upsertConfig(config);
        }
    }

    private void upsertConfig(SysConfig config) {
        assertConfigWriteAllowed(config.getConfigKey());
        // 按 configKey upsert:存在则更新值,不存在则插入(兼容生产缺失的配置键,如 system.logo)
        SysConfig existing = configMapper.selectOne(
                new LambdaQueryWrapper<SysConfig>().eq(SysConfig::getConfigKey, config.getConfigKey()));
        if (existing == null) {
            config.setId(null);
            configMapper.insert(config);
        } else {
            applyExistingConfig(config, existing);
        }
    }

    /** 既有配置键更新：规则版本、权限开关审计与即时感知（S3776 再拆分，语义与原内联逻辑一致）。 */
    private void applyExistingConfig(SysConfig config, SysConfig existing) {
        // 【PR-24 2026-09-19】规则键值变更自动记录版本(append-only,可追溯)
        if (isRuleKey(config.getConfigKey())
                && existing.getConfigValue() != null
                && !existing.getConfigValue().equals(config.getConfigValue())) {
            recordRuleVersion(config.getConfigKey(), existing.getConfigValue(), config.getConfigValue());
        }
        // 【WP1.4】旧值必须在 set 前捕获
        String oldVal = existing.getConfigValue();
        existing.setConfigValue(config.getConfigValue());
        if (config.getDescription() != null) existing.setDescription(config.getDescription());
        configMapper.updateById(existing);
        String key = config.getConfigKey();
        boolean valueChanged = !java.util.Objects.equals(oldVal, config.getConfigValue());
        boolean switchChanged = ADMIN_ONLY_KEYS.contains(key) && oldVal != null && valueChanged;
        boolean readModeChanged = key != null
                && key.startsWith(com.aigicrm.common.auth.AuthorizationService.READ_SWITCH_PREFIX)
                && valueChanged;
        auditSwitchChange(key, oldVal, config.getConfigValue(), switchChanged);
        propagatePermissionCacheChange(switchChanged, readModeChanged);
    }

    /** 【WP1.4】上级/负责人开关变更审计(旧值/新值/操作人)——权限语义键不静默变更。 */
    private void auditSwitchChange(String key, String oldVal, String newVal, boolean switchChanged) {
        if (switchChanged) {
            securityAudit.permissionChange("perm_switch_changed",
                    "key=" + key + " old=" + oldVal + " new=" + newVal);
        }
    }

    /**
     * 权限语义配置变更: 同步清 30s 读模式缓存 + 推进 epoch, 双端已打开页面下一次比对即感知(不再等缓存 TTL)。
     * 【PERM-SCOPE-DELTA-20261202 Q1】上级/负责人两个系统级开关已下线(解析器不再读取, 界面已移除),
     * 对这两键的写入只剩 admin-only 守卫 + 审计; 这里保留 epoch 推进是为了兼容仍在写它们的旧客户端。
     */
    private void propagatePermissionCacheChange(boolean switchChanged, boolean readModeChanged) {
        if (!switchChanged && !readModeChanged) return;
        if (readModeChanged) {
            com.aigicrm.common.auth.AuthorizationService auth = authorizationServiceProvider.getIfAvailable();
            if (auth != null) auth.evictReadMode();
        }
        com.aigicrm.common.auth.PermEpochService epoch = permEpochServiceProvider.getIfAvailable();
        if (epoch != null) epoch.markChanged();
    }

    /** 【PERM-SCOPE-DELTA-20261202 Q1】已下线的两个系统级数据范围开关(解析器已不读取); 键名只留给写入口做 admin-only 守卫 */
    static final String KEY_SUPERIOR_SEE_SUBORDINATE = "perm.superior.see.subordinate";
    static final String KEY_ORG_LEADER_SEE_ORG = "perm.org.leader.see.org";

    /** 【WP1.4 2026-11-13 锁定决策#8】上级/负责人开关 admin-only: 非 admin 写入即 400, 并写审计（开关已下线, 守卫保留） */
    private static final java.util.Set<String> ADMIN_ONLY_KEYS = java.util.Set.of(
            KEY_SUPERIOR_SEE_SUBORDINATE, KEY_ORG_LEADER_SEE_ORG);

    private void assertConfigWriteAllowed(String key) {
        if (key == null || !ADMIN_ONLY_KEYS.contains(key)) return;
        var user = com.aigicrm.security.SecurityUtils.getCurrentUser();
        if (user != null && com.aigicrm.security.SecurityUtils.isAdmin()) return;
        securityAudit.permissionChange("perm_switch_denied_non_admin",
                "key=" + key + " actor=" + (user != null ? user.getUsername() : "anonymous"));
        throw new com.aigicrm.common.BusinessException("该开关仅系统管理员可修改");
    }

    private final com.aigicrm.security.SecurityAuditService securityAudit;
    /** 【WP5 2026-11-13】开关变更即时感知(ObjectProvider 防依赖环; 表未就绪安全) */
    private final org.springframework.beans.factory.ObjectProvider<com.aigicrm.common.auth.PermEpochService> permEpochServiceProvider;

    /** 规则键前缀(变更需记版本):客户规则/评分规则等 */
    private static boolean isRuleKey(String key) {
        return key != null && (key.startsWith("customer.") || key.startsWith("score."));
    }

    private void recordRuleVersion(String ruleKey, String oldValue, String newValue) {
        try {
            com.aigicrm.module.system.entity.SysRuleVersion rv = new com.aigicrm.module.system.entity.SysRuleVersion();
            rv.setRuleKey(ruleKey);
            rv.setOldValue(oldValue);
            rv.setNewValue(newValue);
            try {
                var user = com.aigicrm.security.SecurityUtils.getCurrentUser();
                if (user != null) {
                    rv.setOperatorId(user.getUserId());
                    rv.setOperatorName(user.getUsername());
                }
            } catch (Exception ignore) {
                // 无会话上下文(启动初始化等)时 operator 为空
            }
            ruleVersionMapper.insert(rv);
        } catch (Exception e) {
            // 版本记录失败不阻断配置变更(旁路降级)
            org.slf4j.LoggerFactory.getLogger(SysConfigService.class)
                    .warn("规则版本记录失败 key={}: {}", ruleKey, e.getMessage());
        }
    }
}
