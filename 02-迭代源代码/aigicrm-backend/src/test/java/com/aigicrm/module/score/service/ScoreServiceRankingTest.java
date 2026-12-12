package com.aigicrm.module.score.service;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisMapperBuilderAssistant;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.aigicrm.common.engine.ExportAuditService;
import com.aigicrm.common.scope.OrgScopeResolver;
import com.aigicrm.module.score.entity.BizScoreEntry;
import com.aigicrm.module.score.mapper.BizScoreEntryMapper;
import com.aigicrm.module.score.mapper.BizScoreItemMapper;
import com.aigicrm.module.score.mapper.BizScoreParticipantMapper;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysDeptMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.service.SysDictService;
import com.aigicrm.module.system.service.SysLogService;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.BadSqlGrammarException;

import java.io.Serializable;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【SCORE-RANKING-EMPTY-PERIOD-FIX-DELTA-20261212】学分排行在「一条评分都没有的周期」上的行为。
 *
 * <p>缺陷：{@code ScoreService.userNames} 拿一个空的编号集合去 {@code selectByIds}，拼出来的语句是 {@code WHERE id IN ()}，
 * 数据库报语法错，四个排行 / 统计接口都回 500（接口这一层由 {@code ScoreControllerFullEnvIT} 钉着）。这里比接口层更贴近缺陷：
 * 空集合不去查；有评分的周期照旧拿评过分的那些人的编号去查。</p>
 */
class ScoreServiceRankingTest {

    private final BizScoreEntryMapper entryMapper = mock(BizScoreEntryMapper.class);
    private final SysUserMapper userMapper = mock(SysUserMapper.class);
    private final SysDeptMapper deptMapper = mock(SysDeptMapper.class);

    @BeforeAll
    static void initTableInfo() {
        // LambdaQueryWrapper 依赖实体列缓存(单跑必挂的老坑, 自足 init)
        for (Class<?> t : List.of(BizScoreEntry.class, SysUser.class)) {
            if (TableInfoHelper.getTableInfo(t) == null) {
                TableInfoHelper.initTableInfo(
                        new MybatisMapperBuilderAssistant(new MybatisConfiguration(), ""), t);
            }
        }
    }

    private ScoreService newService() {
        return new ScoreService(mock(BizScoreItemMapper.class), entryMapper, mock(BizScoreParticipantMapper.class), userMapper,
                deptMapper, mock(SysDictService.class), mock(OrgScopeResolver.class),
                new ExportAuditService(mock(SysLogService.class)));
    }

    /** 数据库对「空集合」的真实反应（完整环境的钉里看到的）：拼出 IN ()，MySQL 报语法错 */
    private static BadSqlGrammarException syntaxErrorForAnEmptyCollection() {
        return new BadSqlGrammarException("selectByIds",
                "SELECT id,real_name FROM sys_user WHERE id IN () AND deleted = 0",
                new SQLException("You have an error in your SQL syntax; check the manual that corresponds to your MySQL "
                        + "server version for the right syntax to use near ') AND deleted = 0'"));
    }

    /** 用户表这边的替身：给了编号就照常回，给了空集合就像真库一样报语法错 */
    private void usersTableAnswersLikeTheDatabase() {
        when(userMapper.selectByIds(any())).thenAnswer(call -> {
            Collection<?> ids = call.getArgument(0);
            if (ids.isEmpty()) throw syntaxErrorForAnEmptyCollection();
            return new ArrayList<SysUser>();
        });
    }

    private static BizScoreEntry entry(long userId, int score) {
        BizScoreEntry entry = new BizScoreEntry();
        entry.setUserId(userId);
        entry.setScore(score);
        return entry;
    }

    private static SysUser user(long id) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setRealName("成员" + id);
        return u;
    }

    @Test
    void ranking_forAPeriodNobodyHasScored_isEmpty_andNobodyIsLookedUpWithAnEmptyCollection() {
        // 这个周期（和它的上一年）一条评分都没有
        when(entryMapper.selectList(any())).thenReturn(new ArrayList<>());
        usersTableAnswersLikeTheDatabase();

        List<Map<String, Object>> ranking = newService().ranking("2098全年");

        assertTrue(ranking.isEmpty(), "没有人评分的周期，排行是空的");
        verify(userMapper, never()).selectByIds(any());
    }

    @Test
    void ranking_forAPeriodWithScores_looksUpExactlyThePeopleWhoWereScored() {
        when(entryMapper.selectList(any())).thenReturn(new ArrayList<>(List.of(entry(7L, 5), entry(8L, 9), entry(7L, 2))));
        when(userMapper.selectByIds(any())).thenReturn(new ArrayList<>(List.of(user(7L), user(8L))));
        when(userMapper.selectById(any())).thenAnswer(call -> user(((Number) call.getArgument(0)).longValue()));

        List<Map<String, Object>> ranking = newService().ranking("2099全年");

        assertEquals(List.of(8L, 7L), ranking.stream().map(row -> row.get("userId")).toList(), "按总分降序：8 号 9 分在前");
        verify(userMapper).selectByIds(argThat((Collection<? extends Serializable> lookedUp) ->
                new HashSet<>(lookedUp).equals(Set.of(7L, 8L))));
    }
}
