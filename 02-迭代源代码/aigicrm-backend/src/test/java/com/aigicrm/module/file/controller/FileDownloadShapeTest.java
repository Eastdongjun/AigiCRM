package com.aigicrm.module.file.controller;

import com.aigicrm.architecture.dto.ControllerHttpSupport;
import com.aigicrm.module.approval.service.ApprovalService;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.service.FabushiFolderService;
import com.aigicrm.module.file.service.FileBatchDeleteService;
import com.aigicrm.module.file.service.FileService;
import com.aigicrm.module.system.service.SysUserService;
import com.aigicrm.security.JwtTokenProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.InOrder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.converter.ByteArrayHttpMessageConverter;
import org.springframework.http.converter.ResourceHttpMessageConverter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.RequestBuilder;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 文件控制器里「按地址取文件」的两个下载接口对外的行为（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210，清控制器之前先钉）：
 * 匿名的公开下载、登录后按存储键下载。这两个接口发的是文件本身（不是 JSON），所以单独一个文件。
 * 钉的是：地址怎么解析成存储键、路径穿越和越出 public 这两道防线、找不到 / 没权限 / 本地文件不在时各回什么、
 * 响应头（怎么给文件名、哪些类型只能下载不能内联）。
 * 搬之前，控制器自己拿实体去问服务；搬之后，经门面。这个文件在两种情况下都原样跑、一个字不改。
 * 完整环境里的那一层另见 {@code FileControllerFullEnvIT}。
 */
class FileDownloadShapeTest {

    private static final String DOWNLOAD = "/api/file/download";

    @TempDir
    Path root;

    private final FileService fileService = mock(FileService.class);
    private final FileController controller = ControllerHttpSupport.build(FileController.class, java.util.Map.of(
            FileService.class, fileService,
            FileBatchDeleteService.class, mock(FileBatchDeleteService.class),
            JwtTokenProvider.class, mock(JwtTokenProvider.class),
            SysUserService.class, mock(SysUserService.class),
            ApprovalService.class, mock(ApprovalService.class),
            FabushiFolderService.class, mock(FabushiFolderService.class)));
    /** 这两个接口回的是文件（ResponseEntity&lt;Resource&gt;），要挂上发资源的消息转换器 */
    private final MockMvc mockMvc = ControllerHttpSupport.mockMvc(controller,
            new ResourceHttpMessageConverter(), new ByteArrayHttpMessageConverter());

    // 这两个接口不带登录身份：前后都清一遍，不带别的测试类留在当前线程上的身份进来、也不往外带。
    // 上传根目录也在这里给（@TempDir 是建完对象才注入的，写在构造函数里拿到的是 null）
    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        when(fileService.getLocalFilePath("")).thenReturn(root);
    }

    @AfterEach
    void noLogin() {
        SecurityContextHolder.clearContext();
    }

    // ==================== 匿名的公开下载 ====================

    @Test
    void publicDownload_servesTheFileWithoutALogin_theFileNameComesFromTheRow() throws Exception {
        byte[] bytes = stored("public/7/说明.txt");
        when(fileService.getPublicFileByKey("public/7/说明.txt")).thenReturn(meta(9L, "说明.txt", "public"));

        MvcResult result = ControllerHttpSupport.perform(mockMvc, rawGet(DOWNLOAD + "/public/7/说明.txt"));

        assertEquals(200, status(result), "公开文件匿名可取");
        assertArrayEquals(bytes, result.getResponse().getContentAsByteArray(), "发出去的是磁盘上的字节");
        String disposition = result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION);
        assertEquals("attachment; filename*=UTF-8''" + URLEncoder.encode("说明.txt", StandardCharsets.UTF_8), disposition,
                "文本文件只能下载；文件名取台账上记的那个");
        assertTrue(result.getResponse().getContentType().startsWith("text/plain"), "类型按文件名推断");
    }

    @Test
    void publicDownload_aRowThatIsNotPublic_is403_noRow_is404_fileGone_is404() throws Exception {
        stored("public/7/a.txt");
        when(fileService.getPublicFileByKey("public/7/a.txt"))
                .thenReturn(meta(9L, "a.txt", "private"), (BizFile) null);
        assertStatus(403, DOWNLOAD + "/public/7/a.txt", "台账上那一行不是公开的");
        assertStatus(404, DOWNLOAD + "/public/7/a.txt", "台账上没有这一行");

        when(fileService.getPublicFileByKey("public/7/gone.txt")).thenReturn(meta(10L, "gone.txt", "public"));
        assertStatus(404, DOWNLOAD + "/public/7/gone.txt", "台账上有、磁盘上没有");
    }

    @Test
    void publicDownload_refusesToLeaveTheUploadRoot_andAnythingOutsidePublic() throws Exception {
        stored("private/7/a.txt");

        assertStatus(400, DOWNLOAD + "/public/../../a.txt", "越出上传根目录");
        assertStatus(403, DOWNLOAD + "/public/../private/7/a.txt", "落在根目录里、但不在 public 下");
        verify(fileService, never()).getPublicFileByKey(any());
    }

    @Test
    void publicDownload_imagesAreShownInline_activeContentIsForcedToDownload() throws Exception {
        stored("public/7/a.png", "public/7/a.svg");
        when(fileService.getPublicFileByKey("public/7/a.png")).thenReturn(meta(1L, "a.png", "public"));
        when(fileService.getPublicFileByKey("public/7/a.svg")).thenReturn(meta(2L, "a.svg", "public"));

        assertTrue(header(DOWNLOAD + "/public/7/a.png", HttpHeaders.CONTENT_DISPOSITION).startsWith("inline; "), "图片内联显示");
        assertTrue(header(DOWNLOAD + "/public/7/a.svg", HttpHeaders.CONTENT_DISPOSITION).startsWith("attachment; "), "SVG 只能下载");
        assertTrue(header(DOWNLOAD + "/public/7/a.png", HttpHeaders.CONTENT_TYPE).startsWith("image/png"), "图片的类型");
    }

    // ==================== 登录后按存储键下载 ====================

    @Test
    void keyedDownload_looksTheFileUp_checksTheRightToDownload_thenServesTheBytes() throws Exception {
        byte[] bytes = stored("private/7/a.txt");
        BizFile file = meta(9L, "a.txt", "private");
        when(fileService.getFileByKey("private/7/a.txt")).thenReturn(file);
        when(fileService.canDownloadFile(any(BizFile.class), any())).thenReturn(true);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, rawGet(DOWNLOAD + "/private/7/a.txt"));

        assertEquals(200, status(result));
        assertArrayEquals(bytes, result.getResponse().getContentAsByteArray());
        assertEquals("attachment; filename*=UTF-8''a.txt", result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION),
                "文件名取磁盘上的名字");
        InOrder inOrder = inOrder(fileService);
        inOrder.verify(fileService).getFileByKey("private/7/a.txt");
        inOrder.verify(fileService).canDownloadFile(same(file), any());
    }

    @Test
    void keyedDownload_withoutTheRight_is403_andNothingIsServed() throws Exception {
        stored("private/7/a.txt");
        when(fileService.getFileByKey("private/7/a.txt")).thenReturn(meta(9L, "a.txt", "private"));
        when(fileService.canDownloadFile(any(BizFile.class), any())).thenReturn(false);

        MvcResult result = ControllerHttpSupport.perform(mockMvc, rawGet(DOWNLOAD + "/private/7/a.txt"));

        assertEquals(403, status(result));
        assertEquals(0, result.getResponse().getContentAsByteArray().length, "没权限就不发任何字节");
        assertNull(result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION));
    }

    @Test
    void keyedDownload_unknownKey_is404_andTheRightIsNeverAsked() throws Exception {
        when(fileService.getFileByKey("private/7/nope.txt")).thenReturn(null);

        assertStatus(404, DOWNLOAD + "/private/7/nope.txt", "台账上没有这个存储键");
        verify(fileService, never()).canDownloadFile(any(), any());
    }

    @Test
    void keyedDownload_localFileGone_followsAnHttpAddress_only() throws Exception {
        BizFile elsewhere = meta(9L, "a.txt", "private");
        elsewhere.setOssUrl("https://files.example.invalid/a.txt");
        when(fileService.getFileByKey("private/7/a.txt")).thenReturn(elsewhere);
        when(fileService.canDownloadFile(any(BizFile.class), any())).thenReturn(true);
        assertEquals("https://files.example.invalid/a.txt", header(DOWNLOAD + "/private/7/a.txt", HttpHeaders.LOCATION),
                "本地没有、台账给的是 http(s) 地址：302 过去");

        BizFile notHttp = meta(10L, "a.txt", "private");
        notHttp.setOssUrl("httpx://evil.invalid/a.txt");
        when(fileService.getFileByKey("private/7/b.txt")).thenReturn(notHttp);
        assertStatus(404, DOWNLOAD + "/private/7/b.txt", "不是 http(s) 的地址不跟");

        BizFile noAddress = meta(11L, "a.txt", "private");
        when(fileService.getFileByKey("private/7/c.txt")).thenReturn(noAddress);
        assertStatus(404, DOWNLOAD + "/private/7/c.txt", "本地没有、也没有地址");
    }

    @Test
    void keyedDownload_imagesAreShownInline_activeContentIsForcedToDownload() throws Exception {
        stored("private/7/a.png", "private/7/a.svg");
        when(fileService.getFileByKey("private/7/a.png")).thenReturn(meta(1L, "a.png", "private"));
        when(fileService.getFileByKey("private/7/a.svg")).thenReturn(meta(2L, "a.svg", "private"));
        when(fileService.canDownloadFile(any(BizFile.class), any())).thenReturn(true);

        assertTrue(header(DOWNLOAD + "/private/7/a.png", HttpHeaders.CONTENT_DISPOSITION).startsWith("inline; "), "图片内联显示");
        assertTrue(header(DOWNLOAD + "/private/7/a.svg", HttpHeaders.CONTENT_DISPOSITION).startsWith("attachment; "), "SVG 只能下载");
    }

    @Test
    void keyedDownload_refusesToLeaveTheUploadRoot() throws Exception {
        stored("a.txt");

        assertStatus(400, DOWNLOAD + "/../a.txt", "越出上传根目录");
        verify(fileService, never()).getFileByKey(any());
    }

    // ==================== 夹具与取数 ====================

    /** 一个 GET 请求，地址原样交给控制器（它读的是 requestURI；带 ../ 的地址不能在路上被改写） */
    private static RequestBuilder rawGet(String uri) {
        return servletRequest -> {
            MockHttpServletRequest request = new MockHttpServletRequest("GET", uri);
            request.setRequestURI(uri);
            return request;
        };
    }

    /** 往上传根目录下放文件（可以一次放几个），每个的内容是一串认得出来的字节。返回第一个的字节 */
    private byte[] stored(String... relativePaths) throws Exception {
        byte[] first = null;
        for (String relativePath : relativePaths) {
            byte[] bytes = ("IT夹具-" + relativePath).getBytes(StandardCharsets.UTF_8);
            Files.createDirectories(root.resolve(relativePath).getParent());
            Files.write(root.resolve(relativePath), bytes);
            if (first == null) {
                first = bytes;
            }
        }
        return first;
    }

    private static BizFile meta(long id, String fileName, String scope) {
        BizFile file = new BizFile();
        file.setId(id);
        file.setFileName(fileName);
        file.setFileScope(scope);
        file.setUploaderId(7L);
        return file;
    }

    private int status(MvcResult result) {
        return result.getResponse().getStatus();
    }

    private void assertStatus(int expected, String uri, String what) throws Exception {
        assertEquals(expected, status(ControllerHttpSupport.perform(mockMvc, rawGet(uri))), what);
    }

    private String header(String uri, String name) throws Exception {
        return ControllerHttpSupport.perform(mockMvc, rawGet(uri)).getResponse().getHeader(name);
    }
}
