package com.aigicrm.it;

import org.apache.commons.compress.archivers.zip.ZipArchiveEntry;
import org.apache.commons.compress.archivers.zip.ZipArchiveInputStream;
import org.apache.commons.compress.archivers.zip.ZipArchiveOutputStream;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.CRC32;

/**
 * 【DEPENDENCY-CI-SCAN-DELTA-20261216】造「坏压缩包」的测试辅助：把一份 xlsx 重写一遍，并把第一个条目原样再放一次——
 * 压缩包里就有两个同名的条目（GHSA-gmg8-593g-7mv3 说的就是这种文件：读的人取到哪一个，取决于实现）。
 *
 * <p>读、写都用 Commons Compress：JDK 的 ZipOutputStream 不让写同名条目；JDK 的 ZipInputStream 又读不了
 * FastExcel（POI 5）写出来的流式压缩包（条目大小写在数据描述符里，而且是 8 字节的写法，JDK 21 的流式读取不认）。
 * 写出时全部改成不压缩的存法，条目内容不变。</p>
 */
public final class ZipPoison {

    private ZipPoison() {
    }

    public static byte[] duplicatingFirstEntry(byte[] workbook) throws IOException {
        List<Map.Entry<String, byte[]>> entries = new ArrayList<>();
        try (ZipArchiveInputStream in = new ZipArchiveInputStream(new ByteArrayInputStream(workbook))) {
            byte[] buffer = new byte[8192];
            for (ZipArchiveEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                for (int n = in.read(buffer); n > 0; n = in.read(buffer)) {
                    bytes.write(buffer, 0, n);
                }
                entries.add(Map.entry(entry.getName(), bytes.toByteArray()));
            }
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (ZipArchiveOutputStream zip = new ZipArchiveOutputStream(out)) {
            // 最后一轮把第一个条目再写一遍（i 走到 entries.size() 时取第 0 个）
            for (int i = 0; i <= entries.size(); i++) {
                Map.Entry<String, byte[]> entry = entries.get(i == entries.size() ? 0 : i);
                byte[] bytes = entry.getValue();
                CRC32 crc = new CRC32();
                crc.update(bytes);
                ZipArchiveEntry written = new ZipArchiveEntry(entry.getKey());
                written.setMethod(ZipArchiveEntry.STORED);
                written.setSize(bytes.length);
                written.setCompressedSize(bytes.length);
                written.setCrc(crc.getValue());
                zip.putArchiveEntry(written);
                zip.write(bytes);
                zip.closeArchiveEntry();
            }
        }
        return out.toByteArray();
    }
}
