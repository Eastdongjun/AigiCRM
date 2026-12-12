package com.aigicrm.it;

import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * {@link Mp4Probe} 自己的钉：夹具源片读出来是 7 秒、一条音轨；不是 mp4 的字节被明确拒绝；
 * 另外用手工拼的盒子结构钉住「音轨和视频轨分得清」「64 位的时长头也认得」——夹具源片只有一条视频轨和一条音轨，
 * 条数相同，数串了它看不出来；它的时长头也是 32 位的那种。
 * 视频预览 2026-12-12 修好之后（VIDEO-PREVIEW-FIX-DELTA-20261212），完整环境里的那条用例靠它量「预览不超过 5 秒、没有声音」，
 * 它自己读错了那条断言就没有意义。
 */
class Mp4ProbeTest {

    @Test
    void readsTheLengthAndTheSoundTracks_outOfTheFixtureVideo() {
        byte[] source = Mp4Probe.previewSource();

        assertArrayEquals("ftyp".getBytes(StandardCharsets.US_ASCII), Arrays.copyOfRange(source, 4, 8), "夹具是 mp4");
        assertEquals(7.0, Mp4Probe.seconds(source), "夹具源片 7 秒");
        assertEquals(1, Mp4Probe.audioTracks(source), "夹具源片带一条音轨");
    }

    @Test
    void bytesThatAreNotAnMp4_areRejected() {
        assertThrows(IllegalArgumentException.class, () -> Mp4Probe.seconds("不是视频".getBytes(StandardCharsets.UTF_8)));
        assertThrows(IllegalArgumentException.class, () -> Mp4Probe.audioTracks(new byte[64]));
    }

    @Test
    void soundTracks_areToldApartFromVideoTracks() {
        byte[] sound = track("soun");
        byte[] mp4 = box("moov", box("mvhd", header(1000, 2500)), track("vide"), track("vide"), sound);

        assertEquals(1, Mp4Probe.audioTracks(mp4), "三条轨里只有一条是音轨");
        assertEquals(2.5, Mp4Probe.seconds(mp4), "时长 = 时长 ÷ 时间刻度");
    }

    @Test
    void the64BitHeader_isReadToo() {
        assertEquals(1.5, Mp4Probe.seconds(box("moov", box("mvhd", wideHeader(600, 900)))), "64 位的头：时间刻度在 20、时长在 24");
    }

    /** 一个盒子：4 字节长度（含头）、4 字节类型、内容 */
    private static byte[] box(String type, byte[]... content) {
        ByteBuffer out = ByteBuffer.allocate(8 + Arrays.stream(content).mapToInt(part -> part.length).sum());
        out.putInt(out.capacity()).put(type.getBytes(StandardCharsets.US_ASCII));
        for (byte[] part : content) {
            out.put(part);
        }
        return out.array();
    }

    /** 一条轨：trak → mdia → hdlr；hdlr 的内容是 4 字节版本和标志、4 字节预定义、4 字节类型 */
    private static byte[] track(String handler) {
        return box("trak", box("mdia", box("hdlr", new byte[8], handler.getBytes(StandardCharsets.US_ASCII))));
    }

    /** 32 位的时长头：版本和标志、创建时间、修改时间各 4 字节，然后是时间刻度和时长 */
    private static byte[] header(int timescale, int duration) {
        return ByteBuffer.allocate(20).putInt(0).putInt(0).putInt(0).putInt(timescale).putInt(duration).array();
    }

    /** 64 位的时长头：创建时间、修改时间、时长都是 8 字节，时间刻度仍是 4 字节 */
    private static byte[] wideHeader(int timescale, long duration) {
        byte[] version = {1, 0, 0, 0};
        return ByteBuffer.allocate(32).put(version).putLong(0).putLong(0).putInt(timescale).putLong(duration).array();
    }
}
