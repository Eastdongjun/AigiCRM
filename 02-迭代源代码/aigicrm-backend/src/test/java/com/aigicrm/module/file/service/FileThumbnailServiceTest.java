package com.aigicrm.module.file.service;

import com.aigicrm.module.file.entity.BizFile;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.util.ReflectionTestUtils;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 缩略图按拍摄方向（EXIF Orientation）转正。
 *
 * <p>手机竖拍的照片按横向存储，靠方向标记让看图的一方转正。浏览器显示原图时会自己转，
 * 缩略图是服务端生成的，不读这个标记就会横着——2026-12-06 法布施信息流的小图改用缩略图前补上。</p>
 *
 * <p>样片在测试里现拼：一张 40×20、四角四色（左上红 / 右上绿 / 左下蓝 / 右下白）的非正方形图，
 * 把方向段插到 JPEG 开头。期望的四角颜色按 EXIF 规范的定义推出来（「第 0 行在画面哪一侧、
 * 第 0 列在画面哪一侧」），并与独立实现（Pillow 的 exif_transpose）逐项对过，不依赖被测代码的变换公式。</p>
 */
class FileThumbnailServiceTest {

    @TempDir
    static Path tmp;

    private FileThumbnailService service;
    private Path cacheDir;

    @BeforeEach
    void setUp() throws IOException {
        service = new FileThumbnailService();
        cacheDir = Files.createTempDirectory(tmp, "thumb-cache-");
        ReflectionTestUtils.setField(service, "thumbnailCacheDir", cacheDir.toString());
    }

    /** 存储方向的样片：左上红、右上绿、左下蓝、右下白 */
    @ParameterizedTest(name = "方向 {0} → {1}×{2}，四角 {3}{4}{5}{6}")
    @CsvSource({
            "1, 40, 20, R, G, B, W",
            "2, 40, 20, G, R, W, B",
            "3, 40, 20, W, B, G, R",
            "4, 40, 20, B, W, R, G",
            "5, 20, 40, R, B, G, W",
            "6, 20, 40, B, R, W, G",
            "7, 20, 40, W, G, B, R",
            "8, 20, 40, G, W, R, B",
    })
    void writeThumbnail_jpegWithExifOrientation_isUpright(int orientation, int width, int height,
                                                          String tl, String tr, String bl, String br) throws IOException {
        Path file = exifJpeg("phone.jpg", 40, 20, orientation, true, false);

        BufferedImage thumb = thumbnail(file, "phone.jpg");

        assertEquals(width, thumb.getWidth());
        assertEquals(height, thumb.getHeight());
        assertEquals(List.of(tl, tr, bl, br), corners(thumb));
    }

    /** 真实手机照片的排布：方向段在 JFIF 段之后；字节序也有大端 */
    @ParameterizedTest(name = "大端、方向段在 JFIF 之后，方向 {0}")
    @CsvSource({"6, B, R, W, G", "8, G, W, R, B"})
    void writeThumbnail_exifAfterJfifInBigEndian_isUpright(int orientation, String tl, String tr, String bl,
                                                           String br) throws IOException {
        Path file = exifJpeg("phone.jpg", 40, 20, orientation, false, true);

        BufferedImage thumb = thumbnail(file, "phone.jpg");

        assertEquals(20, thumb.getWidth());
        assertEquals(40, thumb.getHeight());
        assertEquals(List.of(tl, tr, bl, br), corners(thumb));
    }

    /** 走子采样缩小这一条路：600×300 横着存的竖照，转正后是 300×600，再缩到最长边 300（即 150×300） */
    @Test
    void writeThumbnail_largeSidewaysPhoto_isUprightAndScaledTo300px() throws IOException {
        Path file = exifJpeg("large.jpg", 600, 300, 6, true, true);

        BufferedImage thumb = thumbnail(file, "large.jpg");

        assertEquals(150, thumb.getWidth());
        assertEquals(300, thumb.getHeight());
        assertEquals(List.of("B", "R", "W", "G"), corners(thumb));
    }

    /** 方向段坏了、认不出来：一律按「不转」处理，也不能抛错 */
    @ParameterizedTest(name = "残缺方向段 {0}")
    @ValueSource(strings = {"只有段头", "段长不足", "条目数超界", "目录偏移越界", "方向值越界", "字节序不认识", "不是 Exif"})
    void writeThumbnail_damagedExif_isIgnored(String damage) throws IOException {
        byte[] jpeg = jpegBytes(storedImage(40, 20));
        Path file = tmp.resolve("damaged.jpg");
        Files.write(file, damagedExif(jpeg, damage));

        assertEquals(1, FileThumbnailService.jpegExifOrientation(file), "读不出方向应按 1");
        BufferedImage thumb = thumbnail(file, "damaged.jpg");
        assertEquals(40, thumb.getWidth());
        assertEquals(20, thumb.getHeight());
        assertEquals(List.of("R", "G", "B", "W"), corners(thumb), "应与不转时一致");
    }

    @Test
    void jpegExifOrientation_nonJpeg_returnsNormal() throws IOException {
        Path png = tmp.resolve("photo.png");
        ImageIO.write(storedImage(40, 20), "png", png.toFile());
        Path text = tmp.resolve("notes.jpg");
        Files.writeString(text, "not an image at all");

        assertEquals(1, FileThumbnailService.jpegExifOrientation(png));
        assertEquals(1, FileThumbnailService.jpegExifOrientation(text));
    }

    /** 缩略图缓存文件名带格式版本，同一张图第二次直接命中缓存 */
    @Test
    void thumbnailCache_entriesCarryFormatVersionAndAreReused() throws IOException {
        Path file = exifJpeg("cached.jpg", 40, 20, 6, true, false);
        BizFile meta = metadata(920L, "cached.jpg", file);
        MockHttpServletResponse first = new MockHttpServletResponse();
        MockHttpServletResponse second = new MockHttpServletResponse();

        assertTrue(service.writeThumbnail(meta, file, first));
        assertTrue(service.writeThumbnail(meta, file, second));

        try (Stream<Path> entries = Files.list(cacheDir)) {
            List<String> names = entries.map(p -> p.getFileName().toString()).toList();
            assertEquals(1, names.size(), "应只有一个缓存文件: " + names);
            assertTrue(names.get(0).startsWith("920-1-") && names.get(0).contains("-o1-"),
                    "缓存名应以 fileId- 开头并带格式版本: " + names.get(0));
        }
        assertArrayEquals(first.getContentAsByteArray(), second.getContentAsByteArray());
        assertEquals(20, decode(first).getWidth(), "缓存里的也应是转正后的");
    }

    /**
     * 转正之前生成的旧缓存（文件名没有版本标记）不能再被拿来用——哪怕原图已经不在。
     * 旧文件名按转正之前的格式在这里直接拼出来，不依赖被测代码。
     */
    @Test
    void thumbnailCache_entriesFromBeforeOrientationFix_areNotReused() throws Exception {
        Path file = exifJpeg("stale.jpg", 40, 20, 6, true, false);
        BizFile meta = metadata(921L, "stale.jpg", file);
        String oldName = "921-1-" + sha256Prefix(file.getFileName().toString()) + "-" + Files.size(file) + "-"
                + Files.getLastModifiedTime(file).toMillis() + "-300.jpg";
        Path oldEntry = cacheDir.resolve(oldName);
        Files.write(oldEntry, jpegBytes(storedImage(10, 10)));

        // 先按新规则生成一次（证明同一张图在新规则下有自己的缓存），再模拟"原图已不在"
        MockHttpServletResponse fresh = new MockHttpServletResponse();
        assertTrue(service.writeThumbnail(meta, file, fresh));
        try (Stream<Path> entries = Files.list(cacheDir)) {
            entries.filter(p -> !p.getFileName().toString().equals(oldName)).forEach(p -> delete(p));
        }
        Files.delete(file);

        MockHttpServletResponse after = new MockHttpServletResponse();

        assertFalse(service.writeThumbnail(meta, file, after), "原图不在、又没有新格式缓存，应回退原图下载");
        assertEquals(0, after.getContentAsByteArray().length, "不能把旧缓存写进响应");
        assertTrue(Files.exists(oldEntry), "旧缓存只是不再使用，不该被这里删掉");
    }

    private static void delete(Path path) {
        try {
            Files.delete(path);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256Prefix(String value) throws Exception {
        return java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8))).substring(0, 24);
    }

    // ===== 样片 =====

    private BufferedImage thumbnail(Path file, String fileName) throws IOException {
        MockHttpServletResponse resp = new MockHttpServletResponse();
        assertTrue(service.writeThumbnail(metadata(900L, fileName, file), file, resp), "应生成缩略图");
        assertEquals("image/jpeg", resp.getContentType());
        return decode(resp);
    }

    private static BufferedImage decode(MockHttpServletResponse resp) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(resp.getContentAsByteArray()));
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

    /** 40×20 时四角为 红 / 绿 / 蓝 / 白；画成四块色区 */
    private static BufferedImage storedImage(int width, int height) {
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.RED);
        g.fillRect(0, 0, width / 2, height / 2);
        g.setColor(Color.GREEN);
        g.fillRect(width / 2, 0, width - width / 2, height / 2);
        g.setColor(Color.BLUE);
        g.fillRect(0, height / 2, width / 2, height - height / 2);
        g.setColor(Color.WHITE);
        g.fillRect(width / 2, height / 2, width - width / 2, height - height / 2);
        g.dispose();
        return img;
    }

    /** 无损质量的 JPEG，色块边缘不糊 */
    private static byte[] jpegBytes(BufferedImage img) throws IOException {
        Path out = Files.createTempFile(tmp, "jpeg-", ".jpg");
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpg").next();
        try (ImageOutputStream stream = ImageIO.createImageOutputStream(out.toFile())) {
            writer.setOutput(stream);
            ImageWriteParam param = writer.getDefaultWriteParam();
            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            param.setCompressionQuality(1f);
            writer.write(null, new IIOImage(img, null, null), param);
        } finally {
            writer.dispose();
        }
        return Files.readAllBytes(out);
    }

    /** 造一张带拍摄方向的 JPEG；afterJfif = 方向段插在 JFIF 段之后 */
    private static Path exifJpeg(String fileName, int width, int height, int orientation, boolean littleEndian,
                                 boolean afterJfif) throws IOException {
        Path file = tmp.resolve(fileName);
        Files.write(file, withExif(jpegBytes(storedImage(width, height)), exifPayload(orientation, littleEndian),
                afterJfif));
        return file;
    }

    private static byte[] exifPayload(int orientation, boolean littleEndian) {
        byte[] tiff = new byte[26];
        byte order = (byte) (littleEndian ? 'I' : 'M');
        tiff[0] = order;
        tiff[1] = order;
        putShort(tiff, 2, 42, littleEndian);
        putInt(tiff, 4, 8, littleEndian);
        putShort(tiff, 8, 1, littleEndian);
        putShort(tiff, 10, 0x0112, littleEndian);
        putShort(tiff, 12, 3, littleEndian);
        putInt(tiff, 14, 1, littleEndian);
        // SHORT 值在 4 字节字段里靠左存放
        putShort(tiff, 18, orientation, littleEndian);
        byte[] payload = new byte[6 + tiff.length];
        System.arraycopy("Exif\0\0".getBytes(StandardCharsets.US_ASCII), 0, payload, 0, 6);
        System.arraycopy(tiff, 0, payload, 6, tiff.length);
        return payload;
    }

    private static void putShort(byte[] to, int at, int value, boolean littleEndian) {
        if (littleEndian) {
            to[at] = (byte) value;
            to[at + 1] = (byte) (value >>> 8);
        } else {
            to[at] = (byte) (value >>> 8);
            to[at + 1] = (byte) value;
        }
    }

    private static void putInt(byte[] to, int at, int value, boolean littleEndian) {
        for (int i = 0; i < 4; i++) {
            int shift = littleEndian ? 8 * i : 8 * (3 - i);
            to[at + i] = (byte) (value >>> shift);
        }
    }

    /** 把一段内容包成 APP1 段插进 JPEG 开头 */
    private static byte[] app1(byte[] jpeg, byte[] payload, boolean afterJfif) {
        int at = 2;
        if (afterJfif) {
            assertEquals(0xE0, jpeg[3] & 0xFF, "测试前提: ImageIO 写出的 JPEG 开头是 JFIF 段");
            at = 4 + (((jpeg[4] & 0xFF) << 8) | (jpeg[5] & 0xFF));
        }
        int length = payload.length + 2;
        byte[] out = new byte[jpeg.length + 4 + payload.length];
        System.arraycopy(jpeg, 0, out, 0, at);
        out[at] = (byte) 0xFF;
        out[at + 1] = (byte) 0xE1;
        out[at + 2] = (byte) (length >>> 8);
        out[at + 3] = (byte) length;
        System.arraycopy(payload, 0, out, at + 4, payload.length);
        System.arraycopy(jpeg, at, out, at + 4 + payload.length, jpeg.length - at);
        return out;
    }

    private static byte[] withExif(byte[] jpeg, byte[] payload, boolean afterJfif) {
        return app1(jpeg, payload, afterJfif);
    }

    private static byte[] damagedExif(byte[] jpeg, String damage) {
        return switch (damage) {
            case "只有段头" -> app1(jpeg, "Exif\0\0".getBytes(StandardCharsets.US_ASCII), false);
            case "段长不足" -> {
                // 段长写成 4（只够段头自己），内容实际带着，按结构读应判为不合法
                byte[] good = withExif(jpeg, exifPayload(6, true), false);
                byte[] broken = good.clone();
                broken[4] = 0;
                broken[5] = 4;
                yield broken;
            }
            case "条目数超界" -> {
                byte[] payload = exifPayload(6, true);
                payload[6 + 8] = 0x7F;   // 目录里有 0x7F01 个条目，远超这一段的长度
                payload[6 + 9] = 0x01;
                yield withExif(jpeg, payload, false);
            }
            case "目录偏移越界" -> {
                byte[] payload = exifPayload(6, true);
                Arrays.fill(payload, 6 + 4, 6 + 8, (byte) 0x7F);   // 目录偏移指到段外
                yield withExif(jpeg, payload, false);
            }
            case "方向值越界" -> withExif(jpeg, exifPayload(9, true), false);
            case "字节序不认识" -> {
                byte[] payload = exifPayload(6, true);
                payload[6] = 'X';
                payload[6 + 1] = 'Y';
                yield withExif(jpeg, payload, false);
            }
            case "不是 Exif" -> app1(jpeg, "http://ns.adobe.com/xap/1.0/\0<x:xmpmeta/>".getBytes(StandardCharsets.US_ASCII), false);
            default -> throw new IllegalArgumentException(damage);
        };
    }

    private static List<String> corners(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        return List.of(name(img.getRGB(3, 3)), name(img.getRGB(w - 4, 3)), name(img.getRGB(3, h - 4)),
                name(img.getRGB(w - 4, h - 4)));
    }

    private static String name(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        if (Math.abs(r - 255) < 50 && Math.abs(g - 255) < 50 && Math.abs(b - 255) < 50) return "W";
        if (Math.abs(r - 255) < 50 && g < 60 && b < 60) return "R";
        if (Math.abs(g - 255) < 50 && r < 60 && b < 60) return "G";
        if (Math.abs(b - 255) < 50 && r < 60 && g < 60) return "B";
        return "?(" + r + "," + g + "," + b + ")";
    }
}
