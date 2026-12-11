package com.aigicrm.module.file.controller;

import com.aigicrm.architecture.dto.AppJson;
import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.architecture.dto.ControllerJsonPins;
import com.aigicrm.architecture.dto.SampleValues;
import com.aigicrm.common.annotation.AigicrmLog;
import com.aigicrm.module.approval.service.ApprovalService;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.entity.BizFileFolder;
import com.aigicrm.module.file.service.FabushiFolderService;
import com.aigicrm.module.file.service.FileBatchDeleteService;
import com.aigicrm.module.file.service.FileChunkUploadService;
import com.aigicrm.module.file.service.FileService;
import com.aigicrm.module.system.service.SysUserService;
import com.aigicrm.security.JwtTokenProvider;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 文件控制器的 JSON 接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）：
 * 文件夹树、文件分页、上传（含法布施空间的落夹规则）、文件夹增改删、文件删除 / 替换 / 重命名、版本、批量操作、
 * 存储空间、分片上传、分享。按地址取文件的两个下载接口另见 {@code FileDownloadShapeTest}。
 * 搬之前，请求体直接读成实体交给服务、服务给的实体原样发出去；搬之后，请求体读成 Request、经门面转成实体，
 * 出参经门面转成 Response。这个文件在两种情况下都原样跑、一个字不改。
 * 完整环境里的那一层另见 {@code FileControllerFullEnvIT}。
 * （清控制器之后、2026-12-12，补强了两个样例：文件夹树带一层子夹、「分享给我的」带一个非零的总数——原来这两个样例的
 * children / total 都是默认值，钉不住这两栏。）
 */
class FileControllerShapeTest {

    private static final String BASE = "/api/file";

    private final FileService fileService = mock(FileService.class);
    private final FileBatchDeleteService batchDeleteService = mock(FileBatchDeleteService.class);
    private final JwtTokenProvider jwtTokenProvider = mock(JwtTokenProvider.class);
    private final SysUserService userService = mock(SysUserService.class);
    private final ApprovalService approvalService = mock(ApprovalService.class);
    private final FabushiFolderService fabushiFolderService = mock(FabushiFolderService.class);
    private final FileChunkUploadService chunkUploadService = mock(FileChunkUploadService.class);
    private final FileController controller = ControllerHttpSupport.build(FileController.class, Map.of(
            FileService.class, fileService,
            FileBatchDeleteService.class, batchDeleteService,
            JwtTokenProvider.class, jwtTokenProvider,
            SysUserService.class, userService,
            ApprovalService.class, approvalService,
            FabushiFolderService.class, fabushiFolderService));
    private final MockMvc mockMvc = ControllerHttpSupport.mockMvc(controller);

    FileControllerShapeTest() {
        // 分片上传服务是字段注入的（可选依赖），最小环境里要手工挂上
        ReflectionTestUtils.setField(controller, "fileChunkUploadService", chunkUploadService);
    }

    // ==================== 读 ====================

    @Test
    void downloadToken_wrapsTheCurrentTokensIdIntoADownloadToken() {
        when(jwtTokenProvider.getJtiFromToken("主令牌")).thenReturn("jti-1");
        when(jwtTokenProvider.generateDownloadToken(null, "jti-1")).thenReturn("dl-1");

        ControllerJsonPins.assertDataIs(Map.of("token", "dl-1"), mockMvc,
                get(BASE + "/download-token").header("Authorization", "Bearer 主令牌"), "下载令牌里应带着主令牌的编号");

        when(jwtTokenProvider.generateDownloadToken(null, null)).thenReturn("dl-2");
        ControllerJsonPins.assertDataIs(Map.of("token", "dl-2"), mockMvc, get(BASE + "/download-token"), "不带主令牌就没有父编号");
    }

    @Test
    void getFolderTree_defaultsToThePublicScope_andPassesTheScopeThrough() {
        // 样例带一层子夹（2026-12-12 补强）：children 那一栏有东西，「树」的形状才钉得住
        BizFileFolder parent = folder(1L, "样本夹");
        parent.setChildren(List.of(folder(2L, "样本夹里的子夹")));
        List<BizFileFolder> tree = List.of(parent);
        when(fileService.getFolderTree("public", null)).thenReturn(tree);
        when(fileService.getFolderTree("private", null)).thenReturn(List.of());

        ControllerJsonPins.assertDataIs(tree, mockMvc, get(BASE + "/folders"), "不带 scope 时按 public 取");
        ControllerJsonPins.assertDataIs(List.of(), mockMvc, get(BASE + "/folders").param("scope", "private"), "scope 原样传给服务");
    }

    @Test
    void pageFiles_passesEveryParameterByItsName_withTheDefaults() {
        Page<BizFile> page = new Page<>(2, 20);
        page.setRecords(List.of(file(3L, "a.png")));
        Page<BizFile> first = new Page<>(1, 10);
        when(fileService.pageFiles(2, 20, 7L, "private", "关键", null)).thenReturn(page);
        when(fileService.pageFiles(1, 10, null, null, null, null)).thenReturn(first);

        ControllerJsonPins.assertDataIs(page, mockMvc, get(BASE + "/list").param("current", "2").param("size", "20")
                .param("folderId", "7").param("scope", "private").param("keyword", "关键"), "分页应是服务给的那个对象");
        ControllerJsonPins.assertDataIs(first, mockMvc, get(BASE + "/list"), "不带条件时页码 1、每页 10");
    }

    @Test
    void listVersions_isSentExactlyAsTheServiceGivesIt() {
        List<FileService.VersionRow> versions = List.of(new FileService.VersionRow(5L, 2, 12L, "image/png", "a.png", 9L,
                LocalDateTime.of(2026, 12, 11, 8, 30)));
        when(fileService.listVersions(7L)).thenReturn(versions);

        ControllerJsonPins.assertDataIs(versions, mockMvc, get(BASE + "/7/versions"), "版本列表应是服务给的那一列");
    }

    @Test
    void getStorageInfo_isSentExactlyAsTheServiceGivesIt() {
        Map<String, Object> info = new HashMap<>(Map.of("used", 12L, "quota", 1024L));
        when(fileService.getStorageInfo(null)).thenReturn(info);

        ControllerJsonPins.assertDataIs(info, mockMvc, get(BASE + "/storage"), "存储信息应是服务给的那一份");
    }

    @Test
    void storageApplyInfo_addsWhetherAnApplicationIsPending() {
        Map<String, Object> info = new HashMap<>();
        info.put("used", 12L);
        info.put("canApply", true);
        when(userService.storageApplyInfo(null)).thenReturn(info);
        when(approvalService.hasPendingStorageApply(null)).thenReturn(false);

        ControllerJsonPins.assertDataIs(Map.of("used", 12L, "canApply", true, "pending", false), mockMvc,
                get(BASE + "/storage/apply-info"), "没有在途申请：原样带上 pending=false");

        when(approvalService.hasPendingStorageApply(null)).thenReturn(true);
        ControllerJsonPins.assertDataIs(Map.of("used", 12L, "canApply", false, "pending", true,
                "reason", "您已有进行中的存储空间申请，请等待审批完成"), mockMvc,
                get(BASE + "/storage/apply-info"), "有在途申请：不能申请，带上原因");
    }

    @Test
    void sharedToMe_andItsCount_areSentExactlyAsTheServiceGivesThem() {
        // 总数给一个非零的值（2026-12-12 补强）：total / pages 是算出来的，默认的 0 看不出它们有没有被发对
        Page<BizFile> page = new Page<>(2, 5);
        page.setTotal(23L);
        page.setRecords(List.of(file(3L, "a.png")));
        when(fileService.pageSharedToMe(2, 5, "关键")).thenReturn(page);
        when(fileService.countSharedToMe()).thenReturn(3L);

        ControllerJsonPins.assertDataIs(page, mockMvc,
                get(BASE + "/shared-to-me").param("current", "2").param("size", "5").param("keyword", "关键"), "分享给我的分页");
        ControllerJsonPins.assertDataIs(3L, mockMvc, get(BASE + "/shared-to-me/count"), "分享给我的数量");
    }

    // ==================== 上传 ====================

    @Test
    void upload_handsTheFileToTheService_withTheFolderAndTheScope() {
        MockMultipartFile file = part(new byte[]{1, 2});
        BizFile uploaded = file(9L, "a.png");
        when(fileService.upload(file, 7L, "private")).thenReturn(uploaded);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, multipart(BASE + "/upload").file(file)
                .param("folderId", "7").param("scope", "private"));

        ControllerJsonPins.assertDataIs(uploaded, result, "发回去的是服务返回的那一行");
    }

    @Test
    void upload_withoutScopeAndFolder_defaultsToPrivateAndNoFolder() {
        MockMultipartFile file = part(new byte[]{1});
        when(fileService.upload(file, null, "private")).thenReturn(file(9L, "a.png"));

        MvcResult result = ControllerHttpSupport.perform(mockMvc, multipart(BASE + "/upload").file(file));

        assertEquals(200, result.getResponse().getStatus());
        verify(fileService).upload(file, null, "private");
    }

    @Test
    void upload_withAnEmptyFile_isRejectedBeforeReachingTheService() {
        MockMultipartFile empty = part(new byte[0]);

        ControllerJsonPins.assertRejected(ControllerHttpSupport.perform(mockMvc, multipart(BASE + "/upload").file(empty)),
                "请选择要上传的文件");
        verifyNoInteractions(fileService, fabushiFolderService);
    }

    @Test
    void upload_intoFabushiSpace_withoutAFolder_goesToTheShareFolder() {
        MockMultipartFile file = part(new byte[]{1});
        BizFile uploaded = file(9L, "a.png");
        when(fabushiFolderService.shareFolderId()).thenReturn(31L);
        when(fileService.upload(file, 31L, "fabushi")).thenReturn(uploaded);

        MvcResult result = ControllerHttpSupport.perform(mockMvc,
                multipart(BASE + "/upload").file(file).param("scope", "fabushi"));

        ControllerJsonPins.assertDataIs(uploaded, result, "不带夹时落到分享心得系统夹");
    }

    @Test
    void upload_intoFabushiSpace_intoTheBookFolder_isRefusedWithoutTheBookManageCode() {
        MockMultipartFile file = part(new byte[]{1});
        when(fabushiFolderService.isSystemFolder(30L)).thenReturn(true);
        when(fabushiFolderService.bookFolderId()).thenReturn(30L);

        MvcResult result = ControllerHttpSupport.perform(mockMvc,
                multipart(BASE + "/upload").file(file).param("scope", "fabushi").param("folderId", "30"));

        ControllerJsonPins.assertRefused(result, 403, "书籍文件夹仅限书目管理挂载 PDF 上传");
        verifyNoInteractions(fileService);
    }

    @Test
    void upload_intoFabushiSpace_intoTheOtherSystemFolder_goesThere() {
        MockMultipartFile file = part(new byte[]{1});
        BizFile uploaded = file(9L, "a.png");
        when(fabushiFolderService.isSystemFolder(31L)).thenReturn(true);
        when(fabushiFolderService.bookFolderId()).thenReturn(30L);
        when(fileService.upload(file, 31L, "fabushi")).thenReturn(uploaded);

        MvcResult result = ControllerHttpSupport.perform(mockMvc,
                multipart(BASE + "/upload").file(file).param("scope", "fabushi").param("folderId", "31"));

        ControllerJsonPins.assertDataIs(uploaded, result, "分享心得系统夹照常落");
    }

    @Test
    void upload_intoFabushiSpace_intoAnOrdinaryFolder_isRejected() {
        MockMultipartFile file = part(new byte[]{1});
        when(fabushiFolderService.isSystemFolder(55L)).thenReturn(false);

        MvcResult result = ControllerHttpSupport.perform(mockMvc,
                multipart(BASE + "/upload").file(file).param("scope", "fabushi").param("folderId", "55"));

        ControllerJsonPins.assertRejected(result, "法布施空间仅接受系统文件夹（书籍/分享心得）");
        verifyNoInteractions(fileService);
    }

    @Test
    void replaceFile_handsTheFileToTheService() {
        MockMultipartFile file = part(new byte[]{9});
        BizFile replaced = file(9L, "a.png");
        replaced.setVersion(2);
        when(fileService.replaceFile(7L, file)).thenReturn(replaced);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, multipart(BASE + "/7/replace").file(file));

        ControllerJsonPins.assertDataIs(replaced, result, "发回去的是服务返回的那一行");
    }

    @Test
    void replaceFile_withAnEmptyFile_isRejectedBeforeReachingTheService() {
        ControllerJsonPins.assertRejected(ControllerHttpSupport.perform(mockMvc,
                multipart(BASE + "/7/replace").file(part(new byte[0]))), "请选择要替换的文件");
        verifyNoInteractions(fileService);
    }

    // ==================== 文件夹 ====================

    @Test
    void createFolder_handsTheServiceTheBodyReadStraightIntoTheEntity() {
        String body = AppJson.text(SampleValues.fill(BizFileFolder.class));

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BASE + "/folders"), body);

        ControllerJsonPins.assertEmptySuccess(result, "新建成功、不带数据");
        BizFileFolder sent = ControllerJsonPins.received(BizFileFolder.class,
                captor -> verify(fileService).createFolder(captor.capture()));
        ControllerJsonPins.assertSameJson(ControllerJsonPins.read(body, BizFileFolder.class), sent,
                "服务应该收到和「把这段请求体直接读成实体」一模一样的对象");
    }

    @Test
    void renameFolder_passesTheFolderIdAndTheNewNameThrough() {
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/folders/7"), "{\"folderName\":\"新名\"}"),
                "改名成功、不带数据");
        verify(fileService).renameFolder(7L, "新名");

        // 既有行为：不带名字就是 null，由服务自己处理
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/folders/7"), "{}"), "改名成功、不带数据");
        verify(fileService).renameFolder(7L, null);
    }

    @Test
    void deleteFolder_passesTheIdThrough() {
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, delete(BASE + "/folders/7")), "删除成功、不带数据");
        verify(fileService).deleteFolder(7L);
    }

    // ==================== 文件 ====================

    @Test
    void deleteFile_passesTheIdThrough_andStillCarriesItsOperationLogAnnotation() throws Exception {
        ControllerJsonPins.assertEmptySuccess(ControllerHttpSupport.perform(mockMvc, delete(BASE + "/7")), "删除成功、不带数据");
        verify(fileService).deleteFile(7L);

        // 操作日志切面按这个注解记「删除文件 / file」；搬的时候注解得跟着方法走
        AigicrmLog note = FileController.class.getMethod("deleteFile", Long.class).getAnnotation(AigicrmLog.class);
        assertEquals("删除文件", note.action());
        assertEquals("file", note.targetType());
    }

    @Test
    void renameFile_passesTheNewNameThrough_andRepliesWithAnEmptySuccess() {
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/7/rename"), "{\"fileName\":\"新名.txt\"}"),
                "改名成功、不带数据");
        verify(fileService).renameFile(7L, "新名.txt");

        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, put(BASE + "/7/rename"), "{}"), "改名成功、不带数据");
        verify(fileService).renameFile(7L, null);
    }

    @Test
    void rollbackToVersion_passesBothNumbersThrough_andSendsBackWhatTheServiceReturns() {
        BizFile rolled = file(7L, "a.png");
        when(fileService.rollbackToVersion(7L, 2)).thenReturn(rolled);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(BASE + "/7/versions/2/rollback"));

        ControllerJsonPins.assertDataIs(rolled, result, "发回去的是服务返回的那一行");
    }

    @Test
    void batchDelete_passesTheIdsThrough_andSendsBackThePerFileOutcome() {
        Map<Long, String> outcome = new HashMap<>();
        outcome.put(1L, "OK");
        outcome.put(2L, "无权删除");
        when(batchDeleteService.batchDeleteFiles(List.of(1L, 2L))).thenReturn(outcome);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BASE + "/batch-delete"), "{\"ids\":[1,2]}");

        ControllerJsonPins.assertDataIs(outcome, result, "每个文件各自的结果原样发回去");
    }

    @Test
    void batchDelete_withNoIds_handsNullToTheService() {
        when(batchDeleteService.batchDeleteFiles(null)).thenReturn(new HashMap<>());

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BASE + "/batch-delete"), "{}");

        ControllerJsonPins.assertDataIs(Map.of(), result, "不带编号就是 null 交给服务（服务回什么发什么）");
    }

    @Test
    void writesThatStreamTheResponse_handTheIdsAndTheResponseToTheService() {
        ControllerJsonPins.sendJson(mockMvc, post(BASE + "/batch-download"), "{\"ids\":[1,2]}");
        verify(fileService).batchDownload(eq(List.of(1L, 2L)), any(HttpServletResponse.class));

        ControllerHttpSupport.perform(mockMvc, get(BASE + "/7/versions/2/download"));
        verify(fileService).downloadVersion(eq(7L), eq(2), any(HttpServletResponse.class));

        ControllerHttpSupport.perform(mockMvc, get(BASE + "/7/preview"));
        verify(fileService).writeVideoPreview(eq(7L), any(HttpServletResponse.class));
    }

    @Test
    void downloadById_passesTheRangeHeaderAndTheThumbnailFlagThrough() {
        ControllerHttpSupport.perform(mockMvc, get(BASE + "/download/7").header("Range", "bytes=0-").param("thumbnail", "true"));
        verify(fileService).downloadById(eq(7L), eq("bytes=0-"), eq(true), any(HttpServletResponse.class));

        ControllerHttpSupport.perform(mockMvc, get(BASE + "/download/7"));
        verify(fileService).downloadById(eq(7L), eq(null), eq(false), any(HttpServletResponse.class));
    }

    @Test
    void shareFile_passesTheUserIdsThrough_anAbsentListMeansNobody() {
        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/share"), "{\"userIds\":[3,4]}"),
                "分享成功、不带数据");
        verify(fileService).shareFile(7L, List.of(3L, 4L));

        ControllerJsonPins.assertEmptySuccess(ControllerJsonPins.sendJson(mockMvc, post(BASE + "/7/share"), "{}"), "分享成功、不带数据");
        verify(fileService).shareFile(7L, List.of());
    }

    // ==================== 分片上传 ====================

    @Test
    void chunkInit_readsTheFieldsOutOfTheBody() {
        Map<String, Object> init = Map.of("uploadId", "u-1", "chunkSize", 5);
        when(chunkUploadService.init("a.bin", 123L, "md5-1", "private", 7L)).thenReturn(init);

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BASE + "/chunk/init"),
                "{\"fileName\":\"a.bin\",\"fileSize\":123,\"md5\":\"md5-1\",\"scope\":\"private\",\"folderId\":7}");

        ControllerJsonPins.assertDataIs(init, result, "字段逐个取出来交给服务，结果原样发回去");
    }

    @Test
    void chunkInit_withANearlyEmptyBody_defaultsAreNullAndZero() {
        when(chunkUploadService.init(null, 0L, null, null, null)).thenReturn(Map.of());

        MvcResult result = ControllerJsonPins.sendJson(mockMvc, post(BASE + "/chunk/init"), "{}");

        ControllerJsonPins.assertDataIs(Map.of(), result, "没给的字段是 null，大小是 0");
    }

    @Test
    void chunkPut_passesTheUploadIdTheIndexAndTheChunkThrough() {
        MockMultipartFile chunk = part("chunk", new byte[]{5});
        Map<String, Object> progress = Map.of("received", 2);
        when(chunkUploadService.uploadChunk("u-1", 1, chunk)).thenReturn(progress);

        MvcResult result = ControllerHttpSupport.perform(mockMvc,
                multipart(BASE + "/chunk/u-1").file(chunk).param("index", "1"));

        ControllerJsonPins.assertDataIs(progress, result, "分片收下后的进度原样发回去");
    }

    @Test
    void chunkComplete_sendsBackWhatTheServiceReturns() {
        BizFile done = file(9L, "a.bin");
        when(chunkUploadService.complete("u-1")).thenReturn(done);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, post(BASE + "/chunk/u-1/complete"));

        ControllerJsonPins.assertDataIs(done, result, "合并完发回去的是服务返回的那一行");
    }

    // ==================== 辅助 ====================

    private static MockMultipartFile part(byte[] content) {
        return part("file", content);
    }

    private static MockMultipartFile part(String name, byte[] content) {
        return new MockMultipartFile(name, "a.png", "image/png", content);
    }

    private static BizFile file(long id, String name) {
        BizFile file = new BizFile();
        file.setId(id);
        file.setFileName(name);
        file.setFileSize(12L);
        file.setFileType("image/png");
        file.setFileScope("private");
        return file;
    }

    private static BizFileFolder folder(long id, String name) {
        BizFileFolder folder = new BizFileFolder();
        folder.setId(id);
        folder.setFolderName(name);
        return folder;
    }
}
