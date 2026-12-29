package com.aigicrm.common.auth;

import com.aigicrm.security.PermissionCacheService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 【WP3→WP5 2026-11-13】权限版本号服务(规格 §3.1 "一个版本号")。
 * current(): 读 sys_perm_epoch(短 TTL 缓存)。
 * bump(): 版本+1 → 全量失效三件套(grantReader/registry/perm ctx)+旧链路 perm_version 递增兜底。
 * publish(): Redis perm:changed 频道广播(WP5 双端消费: PC visibilitychange + MP onShow 即时刷新;
 *            本 WP 先广播占位, 双端订阅在 WP5 落地)。
 * 所有权限写点(角色/用户角色/范围/岗位/组织/开关/菜单)统一调 bump()(规格 WP5 写点清单)。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PermEpochService {

    public static final String CHANNEL_PERM_CHANGED = "perm:changed";

    private static final long CURRENT_TTL_MS = 30_000L;

    private final JdbcTemplate jdbc;
    private final GrantReader grantReader;
    private final PermActionRegistry registry;
    /** 字符串发布通道：payload 就是纯数字 epoch，订阅端无需反序列化多态 JSON。 */
    private final org.springframework.data.redis.core.StringRedisTemplate redisTemplate;
    /** 【P4.3】本机 WS 会话（ObjectProvider 断环：handler 初次连接时也读本服务的 epoch）。 */
    private final org.springframework.beans.factory.ObjectProvider<PermWebSocketHandler> wsHandlerProvider;
    /**
     * 【TEST-GAP-PC-DEFECTS-DELTA-20261216】跟着权限一起清的按人缓存：激励榜单（按调用人可见范围算、15～30 秒过期）。
     * ObjectProvider 断环、取不到（单测 / 子上下文）就跳过。
     */
    private final org.springframework.beans.factory.ObjectProvider<com.aigicrm.module.incentive.service.IncentiveStatsService>
            incentiveStatsProvider;

    private volatile long cachedAt = 0;
    private volatile long cachedEpoch = 1;

    /** 当前版本号(30s 缓存; bump 后新请求读到新值) */
    public long current() {
        long now = System.currentTimeMillis();
        if (now - cachedAt < CURRENT_TTL_MS) return cachedEpoch;
        synchronized (this) {
            now = System.currentTimeMillis();
            if (now - cachedAt < CURRENT_TTL_MS) return cachedEpoch;
            try {
                Long e = jdbc.queryForObject("SELECT epoch FROM sys_perm_epoch WHERE id = 1", Long.class);
                if (e != null) {
                    cachedEpoch = e;
                    cachedAt = now;
                }
            } catch (Exception ex) {
                log.warn("epoch 读取失败(表未就绪?): {} → 维持缓存值", ex.getMessage());
                if (cachedAt == 0) {
                    cachedEpoch = 1;
                    cachedAt = now;
                }
            }
            return cachedEpoch;
        }
    }

    /**
     * 版本+1 入口(与 markChanged 同一实现——【P2-11 修复 2026-11-13】单一自增点:
     * 全局权限写点统一经 PermissionCacheService.evictAll → afterCommit → markChanged,
     * 不再有第二个自增路径(旧 bump 内嵌 evictAll 会双跳号)。
     * 旧链路 perm_version 自愈由既有写点自身的 bumpAllPermVersions 负责(RolePermScopeService 等),
     * 本服务不再做全表 UPDATE(规格"一个版本号"收敛)。
     */
    public synchronized long bump() {
        return markChanged();
    }

    /**
     * 【WP5 2026-11-13】版本+1 + 新内核缓存失效 + 广播——**不含** evictAll/perm_version
     * (调用方=PermissionCacheService.evictAll, 旧链路失效已由其自身完成; 防递归)。
     * 全部全局权限写点经 evictAll 汇聚至此, 双端下一次请求即感知。
     */
    public synchronized long markChanged() {
        try {
            jdbc.update("UPDATE sys_perm_epoch SET epoch = epoch + 1 WHERE id = 1");
        } catch (Exception e) {
            log.warn("epoch 自增失败(表未就绪?): {}", e.getMessage());
        }
        cachedAt = 0;
        grantReader.evictAll();
        registry.invalidate();
        evictScoreboards();
        long epoch = current();
        // 【P4.3】先通知本机 WS（Redis 故障时本机仍 ≤1s），再扇出到其他实例。
        broadcastLocal(epoch);
        publish();
        return epoch;
    }

    /**
     * 【2026-12-29 修复】调用方已在事务内自增 epoch（权限中心统一保存：SELECT ... FOR UPDATE 防并发窗口，
     * 同事务内 UPDATE sys_perm_epoch SET epoch = epoch + 1）后的提交后收尾：
     * 推进本机缓存/新内核缓存/计分板并广播 WS + Redis，但**不再自增**（避免一次保存 epoch 跳 2、
     * 保存响应里的 epoch 与库内实际值不一致）。
     */
    public synchronized long markChangedAfterBump(long epoch) {
        cachedEpoch = epoch;
        cachedAt = System.currentTimeMillis();
        grantReader.evictAll();
        registry.invalidate();
        evictScoreboards();
        broadcastLocal(epoch);
        publish();
        return epoch;
    }

    /**
     * 【P4.3】Redis 订阅端：其他实例写权限后，本机推进缓存并广播 WS。
     * 收到自己发布的版本（epoch <= cachedEpoch）只刷新时间，不重复广播。
     */
    public synchronized void acceptBroadcast(long epoch) {
        if (epoch <= cachedEpoch) {
            cachedAt = System.currentTimeMillis();
            return;
        }
        cachedEpoch = epoch;
        cachedAt = System.currentTimeMillis();
        grantReader.evictAll();
        registry.invalidate();
        evictScoreboards();
        broadcastLocal(epoch);
    }

    /**
     * 【TEST-GAP-PC-DEFECTS-DELTA-20261216 · CHK-20261216-03】权限一变，跟着权限走的按人缓存要一起清——激励榜单
     * （按调用人可见范围算，15～30 秒过期；原来只在激励记录的写口清，改完范围档位最长 30 秒看到的还是原范围的榜）。
     * 本机写权限（markChanged）和别的实例写权限（acceptBroadcast）都走到这里。清的时候出错不影响权限失效本身。
     */
    private void evictScoreboards() {
        try {
            com.aigicrm.module.incentive.service.IncentiveStatsService stats = incentiveStatsProvider.getIfAvailable();
            if (stats != null) stats.evictScoreboardCacheAfterPermChange();
        } catch (Exception e) {
            log.warn("清激励榜单缓存失败(不影响权限失效): {}", e.getMessage());
        }
    }

    /** 本机 WS 会话广播；handler 不存在（开关关闭/单测）时静默。 */
    private void broadcastLocal(long epoch) {
        try {
            PermWebSocketHandler handler = wsHandlerProvider.getIfAvailable();
            if (handler != null) handler.broadcast(epoch);
        } catch (Exception e) {
            log.warn("本机 WS 广播失败(不影响 epoch): {}", e.getMessage());
        }
    }

    /** 广播(双端刷新；Redis 故障不阻断失效主流程，客户端 1s 轮询兜底) */
    public void publish() {
        try {
            redisTemplate.convertAndSend(CHANNEL_PERM_CHANGED, String.valueOf(current()));
        } catch (Exception e) {
            log.warn("perm:changed 广播失败(Redis?): {}", e.getMessage());
        }
    }
}
