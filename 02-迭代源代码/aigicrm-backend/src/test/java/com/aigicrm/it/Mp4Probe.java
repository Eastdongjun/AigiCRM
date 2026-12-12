package com.aigicrm.it;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/**
 * 测试辅助（2026-12-12，视频预览的行为钉用）：从一段 mp4 的字节里读出时长和音轨数。
 * 只按 ISO BMFF 的盒子结构走一遍（moov → mvhd 里的时长；moov → trak → mdia → hdlr 里的类型），不解码画面和声音，
 * 也不去运行 ffprobe。读不到 moov / mvhd 就抛 IllegalArgumentException——那说明拿到的根本不是 mp4。
 *
 * <p>夹具源片 {@code src/test/resources/it/video-preview-7s.mp4}：64×64、7 秒、带一条正弦音，ffmpeg 的测试图样做的，19 KB。</p>
 *
 * <p>「预览接口的夹具」和它自己的单元用例在用 {@link #previewSource()}；{@link #seconds} / {@link #audioTracks} 从 2026-12-12 修掉
 * 「视频预览永远回 503」（VIDEO-PREVIEW-FIX-DELTA-20261212）起，由那条用例用来量「预览不超过 5 秒、没有声音」。</p>
 */
final class Mp4Probe {

    private Mp4Probe() {
    }

    /** 夹具源片的字节（类路径上的 it/video-preview-7s.mp4） */
    static byte[] previewSource() {
        try (InputStream in = Mp4Probe.class.getResourceAsStream("/it/video-preview-7s.mp4")) {
            if (in == null) {
                throw new IllegalStateException("类路径上没有夹具视频 it/video-preview-7s.mp4");
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** 时长（秒，精确到毫秒） */
    static double seconds(byte[] mp4) {
        int[] moov = need(box(mp4, 0, mp4.length, "moov"), "moov");
        int[] mvhd = need(box(mp4, moov[0], moov[1], "mvhd"), "mvhd");
        boolean version1 = (mp4[mvhd[0]] & 0xFF) == 1;
        long timescale = version1 ? u32(mp4, mvhd[0] + 20) : u32(mp4, mvhd[0] + 12);
        long duration = version1 ? u64(mp4, mvhd[0] + 24) : u32(mp4, mvhd[0] + 16);
        if (timescale <= 0) {
            throw new IllegalArgumentException("mvhd 的时间刻度是 " + timescale + "，不是一段正常的 mp4");
        }
        return Math.round(duration * 1000.0 / timescale) / 1000.0;
    }

    /** 音轨数：每条 trak 里 hdlr 的类型是 soun 的算一条 */
    static int audioTracks(byte[] mp4) {
        int[] moov = need(box(mp4, 0, mp4.length, "moov"), "moov");
        int count = 0;
        int from = moov[0];
        for (int[] trak = box(mp4, from, moov[1], "trak"); trak != null; trak = box(mp4, from, moov[1], "trak")) {
            int[] media = box(mp4, trak[0], trak[1], "mdia");
            int[] handler = media == null ? null : box(mp4, media[0], media[1], "hdlr");
            if (handler != null && "soun".equals(text(mp4, handler[0] + 8, 4))) {
                count++;
            }
            from = trak[1];
        }
        return count;
    }

    /** from 到 to 是同一层的几个盒子：找第一个这个类型的，返回它的内容区间 {起点, 终点}；这一层没有就返回 null */
    private static int[] box(byte[] data, int from, int to, String type) {
        int position = from;
        while (position + 8 <= to) {
            long size = u32(data, position);
            int header = 8;
            if (size == 1) {
                size = u64(data, position + 8);
                header = 16;
            } else if (size == 0) {
                size = to - position;
            }
            if (size < header || position + size > to) {
                return null;
            }
            if (type.equals(text(data, position + 4, 4))) {
                return new int[]{position + header, (int) (position + size)};
            }
            position += size;
        }
        return null;
    }

    private static int[] need(int[] found, String what) {
        if (found == null) {
            throw new IllegalArgumentException("这段字节里找不到 " + what + "：不是一段 mp4");
        }
        return found;
    }

    /** 从 from 起 length 个字节的 ASCII 文字 */
    private static String text(byte[] data, int from, int length) {
        return new String(data, from, length, StandardCharsets.US_ASCII);
    }

    private static long u32(byte[] data, int from) {
        return (data[from] & 255L) << 24 | (data[from + 1] & 255L) << 16 | (data[from + 2] & 255L) << 8 | (data[from + 3] & 255L);
    }

    private static long u64(byte[] data, int from) {
        return u32(data, from) << 32 | u32(data, from + 4);
    }
}
