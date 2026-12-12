package com.aigicrm.module.file.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.aliyun.oss.OSS;
import com.aigicrm.config.OssConfig;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.mapper.BizFileFolderMapper;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.file.mapper.BizFileShareMapper;
import com.aigicrm.module.file.mapper.BizFileVersionMapper;
import com.aigicrm.module.file.service.support.FileServiceFixture;
import com.aigicrm.module.incentive.mapper.BizIncentiveRecordMapper;
import com.aigicrm.module.incentive.service.IncentiveService;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.service.SysConfigService;
import com.aigicrm.security.SecurityAuditService;
import com.aigicrm.security.SecurityUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

/**
 * 视频预览失败的时候，接口回 503 之外还要在日志里说清楚为什么（2026-12-12，VIDEO-PREVIEW-FIX-DELTA）。
 *
 * <p>修之前，「ffmpeg 跑了但没成功」那一支只是回 503，什么都不记；服务器上没装 ffmpeg 时倒是有一句，但看不出用的哪个路径。
 * 这两件事只有单元这一层看得到——完整环境的钉（{@code FileControllerFullEnvIT}）不看日志。</p>
 *
 * <p>夹具：上传目录、预览缓存目录都在本用例的临时目录里；源文件由用例自己写成什么就是什么。
 * 「ffmpeg 跑了但没成功」那条要机器上真有 ffmpeg，没有就跳过（完整环境那条用例同样需要它）。</p>
 *
 * <p>转码名额（2026-12-12，同一份变更单的配套）：转码是同步的，同一时刻最多 {@link FileService#VIDEO_PREVIEW_MAX_CONCURRENT} 个；
 * 名额满了不排队，回 503 并带 {@code Retry-After}。名额怎么发、怎么还、缓存命中要不要名额，只有这一层看得清
 * （完整环境里要凑出「名额刚好占满」得靠时序，会飘）。</p>
 */
class FileServiceVideoPreviewTest {

    private static final long FILE_ID = 501L;
    private static final long UPLOADER = 7L;
    private static final String OSS_KEY = "video-preview-test/source.mp4";

    @TempDir
    Path dir;

    private final BizFileMapper fileMapper = mock(BizFileMapper.class);
    private final FileService svc = FileServiceFixture.create(fileMapper, mock(BizFileFolderMapper.class),
            mock(BizFileShareMapper.class), mock(BizFileVersionMapper.class), mock(SysConfigService.class),
            mock(BizIncentiveRecordMapper.class), mock(SysUserMapper.class), ossClientProvider(), mock(OssConfig.class),
            mock(FolderPermissionService.class), mock(SecurityAuditService.class), mock(JdbcTemplate.class),
            mock(IncentiveService.class));

    private Path uploadDir;
    private Path cacheDir;
    private Path source;
    private BizFile file;
    private final ListAppender<ILoggingEvent> logs = new ListAppender<>();
    private final Logger logger = (Logger) org.slf4j.LoggerFactory.getLogger(FileService.class);

    @BeforeEach
    void setUp() throws IOException {
        uploadDir = Files.createDirectories(dir.resolve("upload"));
        cacheDir = Files.createDirectories(dir.resolve("cache"));
        ReflectionTestUtils.setField(FileServiceFixture.storageOf(svc), "storageType", "local");
        ReflectionTestUtils.setField(FileServiceFixture.storageOf(svc), "uploadDir", uploadDir.toString());
        ReflectionTestUtils.setField(FileServiceFixture.thumbnailOf(svc), "thumbnailCacheDir", cacheDir.toString());
        ReflectionTestUtils.setField(svc, "videoPreviewEnabled", true);
        ReflectionTestUtils.setField(svc, "ffmpegPath", "ffmpeg");

        source = uploadDir.resolve(OSS_KEY);
        Files.createDirectories(source.getParent());
        Files.writeString(source, "这只是一段文字，不是视频", StandardCharsets.UTF_8);
        file = new BizFile();
        file.setId(FILE_ID);
        file.setVersion(1);
        file.setOssKey(OSS_KEY);
        file.setFileName("源文件.mp4");
        file.setFileSize(Files.size(source));
        file.setFileScope("private");
        file.setUploaderId(UPLOADER);
        when(fileMapper.selectById(FILE_ID)).thenReturn(file);

        logs.start();
        logger.addAppender(logs);
    }

    @Test
    void preview_whenFfmpegCannotBeStarted_answers503_andTheLogNamesTheFfmpegItTried() throws Exception {
        // 测试服和生产用的部署镜像（Dockerfile-run）里就没有 ffmpeg：在那些地方预览永远是这个结果
        String missing = uploadDir.resolve("no-such-ffmpeg").toString();
        ReflectionTestUtils.setField(svc, "ffmpegPath", missing);
        MockHttpServletResponse response = new MockHttpServletResponse();

        preview(response);

        assertEquals(503, response.getStatus(), "起不了 ffmpeg：503");
        assertEquals(0, response.getContentAsByteArray().length, "503 不带正文：原文件的字节没有泄露");
        List<String> warnings = warningLines();
        assertEquals(1, warnings.size(), "只记一行告警: " + warnings);
        assertTrue(warnings.get(0).contains("视频预览生成失败") && warnings.get(0).contains("fileId=" + FILE_ID),
                "告警里要有是哪个文件: " + warnings.get(0));
        assertTrue(warnings.get(0).contains("ffmpeg=" + missing), "告警里要有试的是哪个 ffmpeg: " + warnings.get(0));
        assertEquals(0, filesIn(cacheDir), "没有留下任何文件");
        assertEquals(FileService.VIDEO_PREVIEW_MAX_CONCURRENT, svc.previewSlots.availablePermits(), "没转成，名额要还回去");
    }

    @Test
    void preview_whenFfmpegRejectsTheFile_answers503_andTheLogCarriesWhatItPrinted() throws Exception {
        assumeTrue(ffmpegOnPath(), "这台机器的 PATH 里没有 ffmpeg，量不了");
        MockHttpServletResponse response = new MockHttpServletResponse();

        preview(response);

        // 修之前这一支什么都不记
        assertEquals(503, response.getStatus(), "转码失败：503");
        assertEquals(0, response.getContentAsByteArray().length, "503 不带正文：原文件的字节没有泄露");
        List<String> warnings = warningLines();
        assertEquals(1, warnings.size(), "只记一行告警: " + warnings);
        assertTrue(warnings.get(0).contains("视频预览转码失败") && warnings.get(0).contains("fileId=" + FILE_ID),
                "告警里要有是哪个文件: " + warnings.get(0));
        assertTrue(warnings.get(0).contains("退出码="), "告警里要有退出码: " + warnings.get(0));
        assertTrue(warnings.get(0).contains("ffmpeg version"), "告警里要带上 ffmpeg 自己说的话: " + warnings.get(0));
        assertEquals(0, filesIn(cacheDir), "失败的转码不留临时文件");
        assertEquals(FileService.VIDEO_PREVIEW_MAX_CONCURRENT, svc.previewSlots.availablePermits(), "没转成，名额要还回去");
    }

    @Test
    void preview_whenEveryTranscodeSlotIsTaken_answers503WithRetryAfter_andDoesNotTouchTheSlots() throws Exception {
        // 名额先全部占住，相当于同一时刻已经有那么多视频在转码
        assertTrue(svc.previewSlots.tryAcquire(FileService.VIDEO_PREVIEW_MAX_CONCURRENT), "先把名额全占住");
        try {
            MockHttpServletResponse response = new MockHttpServletResponse();

            preview(response);

            assertEquals(503, response.getStatus(), "名额满了：503");
            assertEquals(String.valueOf(FileService.VIDEO_PREVIEW_RETRY_AFTER_SECONDS), response.getHeader(HttpHeaders.RETRY_AFTER),
                    "带 Retry-After：告诉调用方过几秒再来");
            assertEquals(0, response.getContentAsByteArray().length, "不带正文");
            assertEquals(0, svc.previewSlots.availablePermits(), "被挡下的请求没有占到名额，也就不能还名额");
            assertEquals(0, filesIn(cacheDir), "没有去建临时文件");
            assertTrue(warningLines().isEmpty(), "名额满了不是出错，不记告警: " + warningLines());
        } finally {
            svc.previewSlots.release(FileService.VIDEO_PREVIEW_MAX_CONCURRENT);
        }
    }

    @Test
    void preview_whenACachedCopyExists_isServedWithoutNeedingATranscodeSlot() throws Exception {
        // 照被测代码的规则算出缓存名太绕：直接用同一个拼名字的方法，写一份假缓存。量的是「有缓存时不占名额」，不是名字怎么拼
        byte[] cachedBytes = "已经是转好的那一份".getBytes(StandardCharsets.UTF_8);
        Files.write(cacheDir.resolve(FileService.previewCacheKey(source, file)), cachedBytes);
        assertTrue(svc.previewSlots.tryAcquire(FileService.VIDEO_PREVIEW_MAX_CONCURRENT), "先把名额全占住");
        try {
            MockHttpServletResponse response = new MockHttpServletResponse();

            preview(response);

            assertEquals(200, response.getStatus(), "有缓存：不转码，直接给");
            assertArrayEquals(cachedBytes, response.getContentAsByteArray());
            assertNull(response.getHeader(HttpHeaders.RETRY_AFTER), "不是「忙」，不带 Retry-After");
        } finally {
            svc.previewSlots.release(FileService.VIDEO_PREVIEW_MAX_CONCURRENT);
        }
    }

    /** 上传者自己带着身份去要这个文件的预览 */
    private void preview(MockHttpServletResponse response) {
        try (MockedStatic<SecurityUtils> m = mockStatic(SecurityUtils.class)) {
            m.when(SecurityUtils::getCurrentUserId).thenReturn(UPLOADER);
            svc.writeVideoPreview(FILE_ID, response);
        }
    }

    /** 服务打出来的告警（按出现顺序） */
    private List<String> warningLines() {
        return logs.list.stream()
                .filter(e -> e.getLevel() == Level.WARN)
                .map(ILoggingEvent::getFormattedMessage)
                .toList();
    }

    private static long filesIn(Path directory) throws IOException {
        try (Stream<Path> entries = Files.list(directory)) {
            return entries.count();
        }
    }

    /** PATH 里找得到 ffmpeg 就算有。只看目录，不起进程 */
    private static boolean ffmpegOnPath() {
        for (String entry : System.getenv("PATH").split(File.pathSeparator)) {
            if (!entry.isBlank() && Files.isExecutable(Path.of(entry, "ffmpeg"))) return true;
        }
        return false;
    }

    /** 本地存储用不到 OSS，给个空的替身 */
    private static ObjectProvider<OSS> ossClientProvider() {
        return mock();
    }
}
