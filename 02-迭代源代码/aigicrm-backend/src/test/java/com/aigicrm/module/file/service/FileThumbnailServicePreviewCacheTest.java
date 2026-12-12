package com.aigicrm.module.file.service;

import com.aigicrm.module.file.entity.BizFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 视频预览缓存的清理（2026-12-12，VIDEO-PREVIEW-FIX-DELTA 的配套）。
 *
 * <p>预览和缩略图放在同一个目录，但以前只有缩略图有人管：有条目上限、替换或删除文件时会按文件清。
 * 预览转好之后就没人管了，只增不减。现在两样各管各的——预览有自己的上限，按文件清的时候连它的预览一起清；
 * 正在转码的临时文件（名字以 preview-tmp- 开头）谁都不碰。</p>
 *
 * <p>夹具的修改时间都是固定时刻往回推的，不看「现在」。文件内容随便写一个字节：这里只看名字、个数、新旧。</p>
 */
class FileThumbnailServicePreviewCacheTest {

    /** 夹具的基准时刻：所有修改时间都从它往回推 */
    private static final Instant BASE = Instant.parse("2026-01-01T00:00:00Z");

    @TempDir
    Path tmp;

    private FileThumbnailService service;
    private Path cacheDir;

    @BeforeEach
    void setUp() throws IOException {
        service = new FileThumbnailService();
        cacheDir = Files.createTempDirectory(tmp, "thumb-cache-");
        ReflectionTestUtils.setField(service, "thumbnailCacheDir", cacheDir.toString());
    }

    @Test
    void evictThumbnailCache_alsoRemovesThePreviewsOfThatFile_andNothingElse() throws IOException {
        entry("preview-7-1-abc.mp4", 10);
        entry("preview-8-1-abc.mp4", 10);
        entry("preview-tmp-123456.mp4", 10);
        entry("7-1-o1-aaaa-1-2-300.jpg", 10);
        entry("8-1-o1-aaaa-1-2-300.jpg", 10);
        entry("17-1-o1-aaaa-1-2-300.jpg", 10);

        service.evictThumbnailCache(7L);

        assertEquals(List.of("17-1-o1-aaaa-1-2-300.jpg", "8-1-o1-aaaa-1-2-300.jpg", "preview-8-1-abc.mp4",
                "preview-tmp-123456.mp4"), names(), "只清掉 7 号文件的缩略图和预览；别人的、正在转码的临时文件都不动");
    }

    @Test
    void prunePreviewCache_keepsTheNewestOnesAndLeavesFilesBeingWrittenAlone() throws IOException {
        // 比上限多 1 个；另有一个正在转码的临时文件，它最旧
        for (int i = 0; i < FileThumbnailService.PREVIEW_CACHE_MAX_ENTRIES + 1; i++) {
            entry("preview-" + i + "-1-abc.mp4", 1000 - i);
        }
        Path beingWritten = entry("preview-tmp-987654.mp4", 5000);

        service.prunePreviewCache();

        List<String> left = names();
        assertEquals(FileThumbnailService.PREVIEW_CACHE_MAX_ENTRIES + 1, left.size(), "预览清到上限为止，加上那个正在写的临时文件");
        assertEquals(FileThumbnailService.PREVIEW_CACHE_MAX_ENTRIES, left.stream()
                .filter(n -> n.startsWith(FileThumbnailService.PREVIEW_CACHE_PREFIX) && !n.startsWith(FileThumbnailService.PREVIEW_TMP_PREFIX))
                .count(), "留下来的预览正好是上限这么多");
        assertTrue(left.stream().noneMatch(n -> n.equals("preview-0-1-abc.mp4")), "最旧的那个预览被清掉");
        assertTrue(left.contains("preview-1-1-abc.mp4"), "次旧的留着");
        assertTrue(Files.exists(beingWritten), "正在转码的临时文件最旧也不删：删了，正在跑的那次转码就白跑了");
    }

    @Test
    void thumbnailPrune_neitherCountsNorRemovesPreviews() throws IOException {
        // 缩略图比上限多 1 个；预览最旧。缩略图的巡检要是把预览也数进去，多删的就是它
        for (int i = 0; i < 2001; i++) {
            entry(i + "-1-o1-aaaa-" + i + "-1-300.jpg", 1000 + (2001 - i));
        }
        Path preview = entry("preview-9-1-abc.mp4", 9000);
        Path image = image();

        assertTrue(service.writeThumbnail(metadata(900_001L, "photo.jpg", image), image, new MockHttpServletResponse()),
                "先让缩略图巡检跑一次");

        assertEquals(2000, count(".jpg"), "缩略图清到自己的上限（原有的 2001 个 + 这次生成的 1 个，删最旧的 2 个）");
        assertTrue(Files.exists(preview), "预览不占缩略图的名额，也不归缩略图的巡检管");
    }

    // ===== 夹具 =====

    /** 建一个缓存条目：一个字节，修改时间是基准时刻往回推 ageSeconds 秒（数越大越旧） */
    private Path entry(String name, long ageSeconds) throws IOException {
        Path path = cacheDir.resolve(name);
        Files.writeString(path, "x");
        Files.setLastModifiedTime(path, FileTime.from(BASE.minusSeconds(ageSeconds)));
        return path;
    }

    /** 一张 40×20 的小图，给「触发一次缩略图巡检」用 */
    private Path image() throws IOException {
        Path path = Files.createTempFile(tmp, "preview-cache-test-", ".jpg");
        ImageIO.write(new BufferedImage(40, 20, BufferedImage.TYPE_INT_RGB), "jpg", path.toFile());
        return path;
    }

    private static BizFile metadata(long id, String fileName, Path file) throws IOException {
        BizFile meta = new BizFile();
        meta.setId(id);
        meta.setVersion(1);
        meta.setOssKey(file.getFileName().toString());
        meta.setFileName(fileName);
        meta.setFileSize(Files.size(file));
        return meta;
    }

    /** 缓存目录里的文件名，按字典序 */
    private List<String> names() throws IOException {
        try (Stream<Path> entries = Files.list(cacheDir)) {
            return entries.map(p -> p.getFileName().toString()).sorted().toList();
        }
    }

    private long count(String suffix) throws IOException {
        return names().stream().filter(n -> n.endsWith(suffix)).count();
    }
}
