package com.aigicrm.module.system.controller;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.file.service.FileService;
import com.aigicrm.module.system.dto.SysConfigRequest;
import com.aigicrm.module.system.entity.SysConfig;
import com.aigicrm.module.system.service.SysConfigFacade;
import com.aigicrm.module.system.service.SysConfigService;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 【P0 2026-10-17】Logo 匿名读取路径穿越 + system.logo 保存校验回归钉。
 *
 * 旧实现先判 "public/" 前缀再 normalize，`public/../private/x` 可通过校验并匿名读取私密文件；
 * 保存侧也允许任意 URL 落库。修复：normalize 后相对路径首段必须仍为 public；保存仅允许
 * /api/file/download/public/ 开头且不含 ..，并限制平台 admin 修改。
 */
class SysConfigControllerLogoTest {

    @TempDir
    Path root;

    private final SysConfigService configService = mock(SysConfigService.class);
    private final FileService fileService = mock(FileService.class);
    // 【2026-11-03 门槛配置化】控制器新增 CustomerService(双门槛保存变化后全量刷新核心标签), Logo 用例不触达
    private final com.aigicrm.module.customer.service.CustomerService customerService =
            mock(com.aigicrm.module.customer.service.CustomerService.class);
    // 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210】保存的校验搬进了门面：这里用真门面（服务还是替身），校验才跑得到
    private final SysConfigFacade configFacade = new SysConfigFacade(configService, customerService);
    private SysConfigController controller;

    @BeforeEach
    void setUp() {
        reset(configService, fileService);
        controller = new SysConfigController(configService, fileService, configFacade);
        ReflectionTestUtils.setField(controller, "uploadDir", root.toString());
    }

    @Test
    void logo_publicPath_served() throws Exception {
        Path dir = Files.createDirectories(root.resolve("public/1"));
        Files.write(dir.resolve("logo.png"), new byte[]{1, 2, 3});
        when(configService.getValue("system.logo"))
                .thenReturn("/api/file/download/public/1/logo.png");

        ResponseEntity<?> resp = controller.logo();

        assertEquals(200, resp.getStatusCode().value());
        assertEquals("image/png", resp.getHeaders().getContentType().toString());
    }

    @Test
    void logo_traversalToPrivateFile_blocked() throws Exception {
        Path privateDir = Files.createDirectories(root.resolve("private"));
        Files.write(privateDir.resolve("secret.png"), new byte[]{9, 9, 9});
        when(configService.getValue("system.logo"))
                .thenReturn("/api/file/download/public/../private/secret.png");

        ResponseEntity<?> resp = controller.logo();

        // 命中穿越 → 返回透明 SVG 兜底，绝不返回 private 文件
        assertTrue(resp.getHeaders().getContentType().toString().startsWith("image/svg+xml"));
        // 【S1452 2026-11-23】logo() 返回体由 byte[] 收敛为 Resource（占位图用 ByteArrayResource），
        // 断言意图不变：body 里必须是那段透明 SVG，绝不能是 private 文件内容。
        Object body = resp.getBody();
        assertNotNull(body);
        String text = body instanceof byte[] bytes
                ? new String(bytes)
                : new String(((org.springframework.core.io.Resource) body).getContentAsByteArray());
        assertTrue(text.contains("<svg"));
        verify(fileService, never()).getOssUrlByKey("public/../private/secret.png");
    }

    @Test
    void batchUpdate_logoByAdminWithValidPublicPath_saved() {
        SysConfigRequest logo = logo("/api/file/download/public/1/logo.png");
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::isAdmin).thenReturn(true);
            controller.batchUpdate(List.of(logo));
        }
        assertSavedAs(logo);
    }

    @Test
    void batchUpdate_logoByNonAdmin_rejected() {
        SysConfigRequest logo = logo("/api/file/download/public/1/logo.png");
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::isAdmin).thenReturn(false);
            BusinessException ex = batchUpdateRejected(List.of(logo));
            assertEquals(403, ex.getCode());
        }
        verify(configService, never()).batchUpdate(anyList());
    }

    @Test
    void batchUpdate_logoWithTraversal_rejected() {
        SysConfigRequest logo = logo("/api/file/download/public/../private/secret.png");
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::isAdmin).thenReturn(true);
            batchUpdateRejected(List.of(logo));
        }
        verify(configService, never()).batchUpdate(anyList());
    }

    @Test
    void batchUpdate_unchangedLogoDoesNotBlockNonAdminOtherConfigs() {
        SysConfigRequest logo = logo("/api/file/download/public/1/logo.png");
        when(configService.getValue("system.logo"))
                .thenReturn("/api/file/download/public/1/logo.png");
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::isAdmin).thenReturn(false);
            controller.batchUpdate(List.of(logo));
        }
        assertSavedAs(logo);
    }

    @Test
    void batchUpdate_logoWithExternalOrNonPublicUrl_rejected() {
        try (MockedStatic<SecurityUtils> security = mockStatic(SecurityUtils.class)) {
            security.when(SecurityUtils::isAdmin).thenReturn(true);
            batchUpdateRejected(List.of(logo("https://evil.example/logo.png")));
            batchUpdateRejected(List.of(
                    logo("/api/file/download/private/1/logo.png")));
        }
        verify(configService, never()).batchUpdate(anyList());
    }

    private SysConfigRequest logo(String value) {
        SysConfigRequest config = new SysConfigRequest();
        config.setConfigKey("system.logo");
        config.setConfigValue(value);
        return config;
    }

    private BusinessException batchUpdateRejected(List<SysConfigRequest> configs) {
        return assertThrows(BusinessException.class, () -> controller.batchUpdate(configs));
    }

    /** 服务收到的那一列，和「请求体那一段按应用的配置写成 JSON」一模一样（断言的意图没变，只是类型换了） */
    @SuppressWarnings("unchecked")
    private void assertSavedAs(SysConfigRequest config) {
        org.mockito.ArgumentCaptor<List<SysConfig>> captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(configService).batchUpdate(captor.capture());
        assertEquals(com.aigicrm.architecture.dto.AppJson.tree(List.of(config)),
                com.aigicrm.architecture.dto.AppJson.tree(captor.getValue()));
    }
}
