package com.aigicrm.module.system.service;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.DtoShapeChecks;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.system.dto.SysUserRequest;
import com.aigicrm.module.system.dto.SysUserResponse;
import com.aigicrm.module.system.entity.SysUser;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.annotation.JsonIgnore;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.JsonNode;

import java.lang.reflect.Field;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 人员门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，高风险批）。接口级的钉比的是发出去的 JSON 和服务收到的实体，
 * 这里补上 JSON 看不出来的那几条：发出去的都是转过的，不是「类型强转一下、里面还是实体」；
 * 口令和两个微信编号在 Request / Response 上仍然是 {@code @JsonIgnore}（这个控制器最要紧的一条）。
 */
class SysUserFacadeTest {

    private static final List<String> SECRETS = List.of("password", "wechatOpenid", "wechatUnionid");

    private final SysUserService userService = mock(SysUserService.class);
    private final SysUserFacade facade = new SysUserFacade(userService);

    @Test
    void create_convertsBothWays_nothingOfTheEntityIsLeft() {
        SysUserRequest request = request();
        SysUser saved = SampleValues.fill(SysUser.class);
        when(userService.create(any(SysUser.class))).thenReturn("Temp@123456");

        assertEquals("Temp@123456", facade.create(request));

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userService).create(captor.capture());
        assertEquals(AppJson.tree(request), AppJson.tree(captor.getValue()), "服务应该收到和请求体一样的实体");
    }

    @Test
    void update_convertsFirst_thenOverridesTheIdWithTheOneFromThePath() {
        SysUserRequest request = request();
        SysUser expected = AppJson.mapper().readValue(AppJson.text(request), SysUser.class);
        expected.setId(42L);

        facade.update(42L, request);

        ArgumentCaptor<SysUser> captor = ArgumentCaptor.forClass(SysUser.class);
        verify(userService).update(captor.capture());
        assertEquals(AppJson.tree(expected), AppJson.tree(captor.getValue()));
    }

    @Test
    void getById_convertsToAResponse_andIsNullForNobody() {
        SysUser user = SampleValues.fill(SysUser.class);
        when(userService.getById(7L)).thenReturn(user);

        SysUserResponse converted = facade.getById(7L);

        DtoShapeChecks.assertNoEntityInside(converted, SysUser.class);
        assertEquals(AppJson.tree(user), AppJson.tree(converted));
        assertNull(facade.getById(8L), "查不到时门面也回 null（控制器照旧回成功、不带数据）");
    }

    @Test
    void page_convertsEveryRecord_andKeepsThePageItself() {
        Page<SysUser> page = new Page<>(2, 10, 11);
        page.setRecords(List.of(SampleValues.fill(SysUser.class), SampleValues.fill(SysUser.class)));
        when(userService.page(2, 10, "甲", "1,2", 1)).thenReturn(page);
        // 先记下服务给的那一页长什么样：门面转完之后，这个分页对象里的记录就已经被换成出参了
        JsonNode expected = AppJson.tree(page);

        IPage<SysUserResponse> converted = facade.page(2, 10, "甲", "1,2", 1);

        DtoShapeChecks.assertNoEntityInside(converted, SysUser.class);
        assertEquals(expected, AppJson.tree(converted), "分页对象本身和每一条记录都应和服务给的一样");
    }

    @Test
    void thePasswordAndTheWechatIds_stayIgnoredOnBothSides() {
        for (Class<?> type : List.of(SysUserRequest.class, SysUserResponse.class)) {
            assertMarkedIgnored(type);
        }
        SysUser filled = SampleValues.fill(SysUser.class);
        when(userService.getById(7L)).thenReturn(filled);

        JsonNode sent = AppJson.tree(facade.getById(7L));

        for (String name : SECRETS) {
            assertNull(field(request(), name), "请求体里读不出 " + name);
            assertFalse(sent.has(name), "发出去的 JSON 里不该有 " + name);
        }
    }

    private static void assertMarkedIgnored(Class<?> type) {
        for (String name : SECRETS) {
            assertNotNull(field(type, name).getAnnotation(JsonIgnore.class), type.getSimpleName() + "." + name + " 必须标着 @JsonIgnore");
        }
    }

    /** 一段每个字段都填了的请求：和「把实体样例写成 JSON、再读成 Request」是同一个东西 */
    private static SysUserRequest request() {
        return AppJson.mapper().readValue(AppJson.text(SampleValues.fill(SysUser.class)), SysUserRequest.class);
    }

    private static Field field(Class<?> type, String name) {
        try {
            return type.getDeclaredField(name);
        } catch (NoSuchFieldException e) {
            throw new IllegalStateException(type.getSimpleName() + " 里没有字段 " + name, e);
        }
    }

    private static Object field(Object target, String name) {
        Field field = field(target.getClass(), name);
        try {
            field.setAccessible(true);
            return field.get(target);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("读不到字段 " + name, e);
        }
    }
}
