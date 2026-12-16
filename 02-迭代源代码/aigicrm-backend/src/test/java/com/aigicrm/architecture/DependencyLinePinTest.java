package com.aigicrm.architecture;

import org.bouncycastle.crypto.digests.SM3Digest;
import org.bouncycastle.crypto.macs.HMac;
import org.bouncycastle.crypto.params.KeyParameter;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.junit.jupiter.api.Test;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 【DEPENDENCY-CI-SCAN-DELTA-20261216】供应链钉：BouncyCastle 只允许 jdk18on 这条工件线在类路径上。
 *
 * <p>短信 SDK（dysmsapi20170525 → openapiutil 0.2.1）原来带着 bcprov / bcpkix / bcutil-jdk15on 1.70：这条工件线到
 * 1.70 就停了，bcpkix 的两条 GHSA 的修复版都在改名后的 jdk18on 线上。pom 里把 jdk15on 整体排除、换成
 * bcpkix-jdk18on。openapiutil 只引用六个 BouncyCastle 的接口 / 类（都在它的 checkRSASecret 里：SM3 摘要 + HMac），
 * 这里钉两件事：① 这六个类都从 bcprov-jdk18on 加载；② 按 SDK 的用法（轻量 API：HMac 包 SM3Digest、KeyParameter
 * 给密钥）算出来的 HMAC-SM3，和 JDK 的标准接口算出来的一样。</p>
 */
class DependencyLinePinTest {

    /** openapiutil 0.2.1 的 Client.class 里引用到的全部 BouncyCastle 类（查字节码常量池得到的清单） */
    private static final List<String> SDK_REFERENCES = List.of(
            "org.bouncycastle.crypto.CipherParameters",
            "org.bouncycastle.crypto.Digest",
            "org.bouncycastle.crypto.digests.SM3Digest",
            "org.bouncycastle.crypto.macs.HMac",
            "org.bouncycastle.crypto.params.KeyParameter",
            "org.bouncycastle.jce.provider.BouncyCastleProvider");

    private static final String SECRET = "r19b-pin-secret";
    private static final String MESSAGE = "跟进日志→任务，同一事务";

    @Test
    void theSixClassesTheSmsSdkReferences_allLoadFromTheJdk18onJar() throws Exception {
        for (String name : SDK_REFERENCES) {
            Class<?> type = Class.forName(name);
            String jar = type.getProtectionDomain().getCodeSource().getLocation().toString();
            assertTrue(jar.contains("bcprov-jdk18on-"), name + " 应来自 bcprov-jdk18on，实际: " + jar);
        }
    }

    @Test
    void hmacSm3_throughTheLightweightApiTheSmsSdkUses_matchesTheJdkImplementation() throws Exception {
        byte[] key = SECRET.getBytes(StandardCharsets.UTF_8);
        byte[] message = MESSAGE.getBytes(StandardCharsets.UTF_8);

        // 和 openapiutil.Client.checkRSASecret 同样的调用顺序：new HMac(new SM3Digest()) → init(KeyParameter) → update → doFinal
        HMac hMac = new HMac(new SM3Digest());
        hMac.init(new KeyParameter(key));
        hMac.update(message, 0, message.length);
        byte[] viaLightweight = new byte[hMac.getMacSize()];
        hMac.doFinal(viaLightweight, 0);

        Mac jce = Mac.getInstance("HmacSM3", new BouncyCastleProvider());
        jce.init(new SecretKeySpec(key, "HmacSM3"));
        byte[] viaJce = jce.doFinal(message);

        assertEquals(hex(viaJce), hex(viaLightweight));
        assertEquals("09bac9d02d4a2f49b36f22a071a1c3a314c4fc6ffcd825ac2966714908511271", hex(viaLightweight));
    }

    private static String hex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) sb.append(String.format("%02x", b));
        return sb.toString();
    }
}
