package com.aigicrm.module.sea.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.module.customer.dto.CustomerImportResult;
import com.aigicrm.module.sea.entity.BizSeaConfig;
import com.aigicrm.module.sea.entity.BizSeaPool;
import com.aigicrm.module.sea.service.SeaClaimRecordService;
import com.aigicrm.module.sea.service.SeaConfigService;
import com.aigicrm.module.sea.service.SeaExportService;
import com.aigicrm.module.sea.service.SeaService;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.multipart.MultipartFile;
import tools.jackson.databind.JsonNode;

import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 公海控制器十二个接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 高风险批，清控制器之前先钉）。
 * 搬之前，公海列表把池记录原样发出去，公海池配置的新建 / 编辑直接拿实体当请求体、两个列表把配置实体原样发出去；
 * 搬之后，请求体读成 Request、经门面转成实体，出参经门面转成 Response。这个文件在两种情况下都原样跑、一个字不改。
 * 其余入参出参本来就是 Map / 文件 / 基本类型的接口一并钉住，是为了证明搬的时候它们一行没变。
 * 完整环境里的那一层另见 {@code SeaControllerFullEnvIT}。
 */
class SeaControllerShapeTest {

    private static final String BASE = "/api/sea";
    private static final String SPREADSHEET = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";

    private final SeaService seaService = mock(SeaService.class);
    private final SeaConfigService seaConfigService = mock(SeaConfigService.class);
    private final SeaClaimRecordService claimRecordService = mock(SeaClaimRecordService.class);
    private final SeaExportService exportService = mock(SeaExportService.class);
    private final MockMvc mockMvc = ControllerHttpSupport.mockMvc(SeaController.class, Map.of(
            SeaService.class, seaService, SeaConfigService.class, seaConfigService,
            SeaClaimRecordService.class, claimRecordService, SeaExportService.class, exportService));

    // ==================== 读：公海列表、统计、捞取记录 ====================

    @Test
    void page_withoutParameters_usesTheRecordedDefaults() {
        Page<BizSeaPool> page = pageOf();
        when(seaService.page(1, 15, null, null, null, null, null, null)).thenReturn(page);

        ControllerJsonPins.assertDataIs(page, mockMvc, get(BASE + "/list"), "不带参数时应是第 1 页、每页 15 条、不筛");
    }

    @Test
    void page_passesTheEightParametersThrough_andSendsBackTheServicePage() {
        Page<BizSeaPool> page = pageOf();
        when(seaService.page(2, 10, "化工", "到期", "甲", 3L, 4L, "pending")).thenReturn(page);
        // 先记下服务给的那一页长什么样：控制器转完之后，这个分页对象里的记录已经被换成出参了（分页对象是原地转的）
        JsonNode expected = AppJson.tree(page);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, get(BASE + "/list").param("current", "2").param("size", "10")
                .param("industry", "化工").param("enterReason", "到期").param("keyword", "甲").param("poolId", "3").param("deptId", "4")
                .param("status", "pending"));

        assertEquals(expected, ControllerJsonPins.json(result).get("data"), "公海列表应是服务给的那一页");
    }

    @Test
    void statistics_isSentExactlyAsTheServiceGivesIt() {
        Map<String, Long> statistics = Map.of("total", 3L, "claimed", 1L);
        when(seaService.statistics()).thenReturn(statistics);

        ControllerJsonPins.assertDataIs(statistics, mockMvc, get(BASE + "/statistics"), "统计应是服务给的那一份");
    }

    @Test
    void claimRecords_passesTheSixParametersThrough_andSendsBackWhatTheServiceGives() {
        Map<String, Object> records = Map.of("total", 3L, "rows", List.of(Map.of("id", 1)));
        when(claimRecordService.claimRecords(2, 10, "success", "2026-01-01", "2026-01-31", "甲")).thenReturn(records);

        ControllerJsonPins.assertDataIs(records, mockMvc, get(BASE + "/claim-records").param("current", "2").param("size", "10")
                .param("status", "success").param("dateFrom", "2026-01-01").param("dateTo", "2026-01-31").param("keyword", "甲"),
                "捞取记录应是服务给的那一份");
    }

    // ==================== 写：删除、导入 ====================

    @Test
    void deletePool_passesTheIdThrough() {
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, delete(BASE + "/pool/42")), "删除成功、不带数据");

        verify(seaService).deletePool(42L);
    }

    @Test
    void importToSea_handsTheFileToTheService_andSendsBackWhatTheServiceGives() throws Exception {
        byte[] bytes = {1, 2, 3};
        CustomerImportResult imported = new CustomerImportResult();
        imported.setTotalCount(3);
        imported.setSuccessCount(2);
        imported.getFailures().add(new CustomerImportResult.FailDetail(4, "甲", "缺列"));
        when(seaService.importToSea(any(MultipartFile.class))).thenReturn(imported);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, upload("海.xlsx", bytes));

        ControllerJsonPins.assertDataIs(imported, result, "导入结果应是服务给的那一份");
        MultipartFile sent = receivedFile();
        assertEquals("海.xlsx", sent.getOriginalFilename(), "服务应拿到原来的文件名");
        assertArrayEquals(bytes, sent.getBytes(), "服务应拿到原来的内容");
    }

    @Test
    void importToSea_withAnEmptyFile_isRejectedBeforeReachingTheService() {
        ControllerJsonPins.assertRejected(ControllerHttpSupport.perform(mockMvc, upload("海.xlsx", new byte[0])), "请选择要导入的文件");

        verifyNoInteractions(seaService);
    }

    @Test
    void importToSea_withAWrongExtension_isRejectedBeforeReachingTheService() {
        ControllerJsonPins.assertRejected(ControllerHttpSupport.perform(mockMvc, upload("海.csv", new byte[]{1})), "仅支持 .xlsx 或 .xls 格式的文件");

        verifyNoInteractions(seaService);
    }

    // ==================== 导出 ====================

    @Test
    void export_setsTheSpreadsheetHeaders_andHandsTheFiltersToTheExporter() throws Exception {
        MvcResult result = ControllerHttpSupport.perform(mockMvc, get(BASE + "/export").param("industry", "化工").param("enterReason", "到期")
                .param("keyword", "甲").param("poolId", "3").param("deptId", "4").param("status", "pending"));

        assertEquals(SPREADSHEET, result.getResponse().getContentType(), "导出：内容类型");
        assertEquals("attachment;filename=" + URLEncoder.encode("公海客户导出.xlsx", StandardCharsets.UTF_8),
                result.getResponse().getHeader("Content-Disposition"), "导出：文件名");
        verify(exportService).writeExport(any(OutputStream.class), eq("化工"), eq("到期"), eq("甲"), eq(3L), eq(4L), eq("pending"));
    }

    // ==================== 公海池配置 ====================

    @Test
    void listConfigs_isSentExactlyAsTheServiceGivesIt() {
        List<BizSeaConfig> configs = List.of(config(7L), config(8L));
        when(seaConfigService.list()).thenReturn(configs);

        ControllerJsonPins.assertDataIs(configs, mockMvc, get(BASE + "/configs"), "配置列表应是服务给的那一份");
    }

    @Test
    void listVisibleConfigs_isSentExactlyAsTheServiceGivesIt() {
        List<BizSeaConfig> configs = List.of(config(7L));
        when(seaConfigService.listVisible()).thenReturn(configs);

        ControllerJsonPins.assertDataIs(configs, mockMvc, get(BASE + "/configs/visible"), "可见的池应是服务给的那一份");
    }

    @Test
    void orgTree_isSentExactlyAsTheServiceGivesIt() {
        List<Map<String, Object>> tree = List.of(Map.of("id", 1, "label", "甲"));
        when(seaConfigService.buildOrgTree()).thenReturn(tree);

        ControllerJsonPins.assertDataIs(tree, mockMvc, get(BASE + "/org-tree"), "组织树应是服务给的那一份");
    }

    @Test
    void createConfig_handsTheServiceTheBodyReadStraightIntoTheEntity() {
        String body = AppJson.text(config(99L));

        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/configs"), body), "新建成功、不带数据");

        BizSeaConfig sent = ControllerJsonPins.received(BizSeaConfig.class, captor -> verify(seaConfigService).create(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizSeaConfig.class), sent, "服务应收到和请求体一样的实体");
    }

    @Test
    void createConfig_withABlankOrMissingName_isStillHandedToTheService() {
        // 既有行为：「公海池名称不能为空」是编辑时才拦的，新建不拦、原样交给服务
        ControllerJsonPins.sendJson(mockMvc, post(BASE + "/configs"), "{\"poolName\":\"  \"}");
        ControllerJsonPins.sendJson(mockMvc, post(BASE + "/configs"), "{}");

        ArgumentCaptor<BizSeaConfig> sent = ArgumentCaptor.forClass(BizSeaConfig.class);
        verify(seaConfigService, times(2)).create(sent.capture());
        assertEquals("  ", sent.getAllValues().get(0).getPoolName(), "名称只有空格的新建应原样交给服务");
        assertNull(sent.getAllValues().get(1).getPoolName(), "没给名称的新建应原样交给服务");
    }

    @Test
    void updateConfig_takesTheIdFromThePath_andEverythingElseFromTheBody() {
        String body = AppJson.text(config(99L));
        BizSeaConfig expected = ControllerJsonPins.read(body, BizSeaConfig.class);
        expected.setId(42L);

        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/configs/42"), body), "编辑成功、不带数据");

        ControllerJsonPins.assertSameJson(expected,
                ControllerJsonPins.received(BizSeaConfig.class, captor -> verify(seaConfigService).update(captor.capture())),
                "编号取路径上的，其余取请求体的");
    }

    @Test
    void updateConfig_withABlankPoolName_isRejectedBeforeReachingTheService() {
        ControllerJsonPins.assertRejected(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/configs/42"), "{\"poolName\":\"  \"}"),
                "公海池名称不能为空");

        verifyNoInteractions(seaConfigService);
    }

    @Test
    void deleteConfig_passesTheIdThrough() {
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, delete(BASE + "/configs/42")), "删除成功、不带数据");

        verify(seaConfigService).delete(42L);
    }

    // ==================== 辅助 ====================

    private static Page<BizSeaPool> pageOf() {
        Page<BizSeaPool> page = new Page<>(2, 10, 11);
        BizSeaPool first = SampleValues.fill(BizSeaPool.class);
        first.setId(7L);
        BizSeaPool second = SampleValues.fill(BizSeaPool.class);
        second.setId(8L);
        page.setRecords(List.of(first, second));
        return page;
    }

    private static BizSeaConfig config(long id) {
        BizSeaConfig config = SampleValues.fill(BizSeaConfig.class);
        config.setId(id);
        return config;
    }

    private static org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder upload(String filename, byte[] bytes) {
        return multipart(BASE + "/import").file(new MockMultipartFile("file", filename, "application/octet-stream", bytes));
    }

    private MultipartFile receivedFile() {
        ArgumentCaptor<MultipartFile> captor = ArgumentCaptor.forClass(MultipartFile.class);
        verify(seaService).importToSea(captor.capture());
        return captor.getValue();
    }
}
