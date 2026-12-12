package com.aigicrm.module.fabushi.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.fabushi.entity.BizFabushiPost;
import com.aigicrm.module.fabushi.mapper.BizFabushiBookMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiCommentMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiLikeMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiPostAttachmentMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiPostMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiReadStatusMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiSectionMapper;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.security.SecurityAuditService;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【FABUSHI-DELTA-20261212 C6 · R1 / R5】内容列表的两个可选项：只看谁的（owner）、哪个方向（order）。
 * 不传就是原来的样子。断言的是真正交给查询的那串条件（抓到传给查询器的条件对象来看），不看返回值。
 */
class FabushiPostListQueryTest {

    /** 条件里某个参数位的名字：用它到参数表里取出真正比对的值 */
    private static final Pattern PARAM = Pattern.compile("MPGENVAL(\\d+)");

    private final BizFabushiPostMapper postMapper = mock(BizFabushiPostMapper.class);
    private final FabushiPostService svc = new FabushiPostService(
            postMapper, mock(BizFabushiBookMapper.class), mock(BizFabushiCommentMapper.class),
            mock(BizFabushiLikeMapper.class), mock(FabushiRecitationService.class),
            mock(BizFabushiReadStatusMapper.class), mock(BizFabushiPostAttachmentMapper.class),
            mock(SysUserMapper.class), mock(BizFileMapper.class), mock(SecurityAuditService.class),
            mock(BizFabushiSectionMapper.class));

    @BeforeEach
    void initLambdaCache() {
        com.baomidou.mybatisplus.core.MybatisConfiguration cfg = new com.baomidou.mybatisplus.core.MybatisConfiguration();
        org.apache.ibatis.builder.MapperBuilderAssistant assistant =
                new org.apache.ibatis.builder.MapperBuilderAssistant(cfg, "");
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant, BizFabushiPost.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant,
                com.aigicrm.module.fabushi.entity.BizFabushiLike.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant,
                com.aigicrm.module.fabushi.entity.BizFabushiReadStatus.class);
        com.baomidou.mybatisplus.core.metadata.TableInfoHelper.initTableInfo(assistant,
                com.aigicrm.module.fabushi.entity.BizFabushiComment.class);
    }

    // ---------- 只看谁的 ----------

    @Test
    void ownerMe_onlyTheViewersOwnRows() {
        LambdaQueryWrapper<BizFabushiPost> qw = queryHandedToTheMapper(7L, "me", null);

        assertEquals(7L, valueComparedWith(qw, "user_id = "), "「只看自己的」应加一条「发布人 = 当前人」");
        assertFalse(qw.getSqlSegment().contains("user_id <>"), "不应同时带「不等于」的条件");
    }

    @Test
    void ownerOthers_everybodyButTheViewer() {
        LambdaQueryWrapper<BizFabushiPost> qw = queryHandedToTheMapper(7L, "others", null);

        assertEquals(7L, valueComparedWith(qw, "user_id <> "), "「不含自己的」应加一条「发布人 ≠ 当前人」");
        assertFalse(qw.getSqlSegment().contains("user_id = "), "不应同时带「等于」的条件");
    }

    @Test
    void noOwner_noConditionOnWhoPublishedIt_andNewestFirstAsBefore() {
        LambdaQueryWrapper<BizFabushiPost> qw = queryHandedToTheMapper(7L, null, null);

        assertFalse(qw.getSqlSegment().contains("user_id"), "不传 owner 不按发布人过滤（原来的样子）");
        assertFalse(qw.getParamNameValuePairs().containsValue(7L), "当前人的编号不应出现在条件参数里");
        assertTrue(qw.getSqlSegment().endsWith("ORDER BY created_at DESC,id DESC"),
                "不传 order 仍是最新在前、编号兜底，实际: " + qw.getSqlSegment());
    }

    @Test
    void blankOwnerAndBlankOrder_countAsNotGiven() {
        LambdaQueryWrapper<BizFabushiPost> qw = queryHandedToTheMapper(7L, "  ", "");

        assertFalse(qw.getSqlSegment().contains("user_id"), "空白的 owner 等于没传");
        assertTrue(qw.getSqlSegment().endsWith("ORDER BY created_at DESC,id DESC"), "空白的 order 等于没传");
    }

    @Test
    void ownerOtherThanMeOrOthers_isRefused_beforeQuerying() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.page(new FabushiPostService.PageQuery(null, null, null, false, 7L, null, 1, 10), "everyone", null));

        assertEquals(400, ex.getCode(), "owner 传错回 400");
        verify(postMapper, never()).selectPage(any(), any());
    }

    @Test
    void ownerGivenButNobodyIsSignedIn_isRefused() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.page(new FabushiPostService.PageQuery(null, null, null, false, null, null, 1, 10), "others", null));

        assertEquals(401, ex.getCode(), "不知道当前人是谁，就分不出「自己的」——不查，回 401");
        verify(postMapper, never()).selectPage(any(), any());
    }

    // ---------- 哪个方向 ----------

    @Test
    void orderAsc_oldestFirst_stillEndingWithTheIdTieBreaker() {
        LambdaQueryWrapper<BizFabushiPost> qw = queryHandedToTheMapper(7L, null, "asc");

        assertTrue(qw.getSqlSegment().endsWith("ORDER BY created_at ASC,id ASC"),
                "「前至后」按时间和编号升序；编号兜底不能丢（INV-13），实际: " + qw.getSqlSegment());
    }

    @Test
    void orderOtherThanAsc_isRefused_beforeQuerying() {
        BusinessException ex = assertThrows(BusinessException.class,
                () -> svc.page(new FabushiPostService.PageQuery(null, null, null, false, 7L, null, 1, 10), null, "newest"));

        assertEquals(400, ex.getCode(), "order 传错回 400");
        verify(postMapper, never()).selectPage(any(), any());
    }

    // ---------- 取数 ----------

    /** 按给的两个可选项查一遍，返回查询器真正拿到的那个条件对象 */
    @SuppressWarnings("unchecked")
    private LambdaQueryWrapper<BizFabushiPost> queryHandedToTheMapper(Long viewerId, String owner, String order) {
        when(postMapper.selectPage(any(), any())).thenReturn(new Page<>(2, 10));
        svc.page(new FabushiPostService.PageQuery("songdu", null, null, false, viewerId, null, 2, 10), owner, order);
        ArgumentCaptor<Wrapper<BizFabushiPost>> captor = ArgumentCaptor.forClass(Wrapper.class);
        verify(postMapper).selectPage(any(), captor.capture());
        return (LambdaQueryWrapper<BizFabushiPost>) captor.getValue();
    }

    /** 条件里这一处比较（如 "user_id = "）真正比对的值：顺着条件里的参数位名字到参数表里取 */
    private static Object valueComparedWith(LambdaQueryWrapper<BizFabushiPost> qw, String comparison) {
        String segment = qw.getSqlSegment();
        int at = segment.indexOf(comparison);
        assertTrue(at >= 0, "条件里应有「" + comparison + "」，实际: " + segment);
        Matcher matcher = PARAM.matcher(segment.substring(at));
        assertTrue(matcher.find(), "条件里应有参数位，实际: " + segment);
        return qw.getParamNameValuePairs().get("MPGENVAL" + matcher.group(1));
    }
}
