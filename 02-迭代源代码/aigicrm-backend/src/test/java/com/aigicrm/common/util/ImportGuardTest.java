package com.aigicrm.common.util;

import com.aigicrm.common.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 【BS-D 2026-09-19】导入资源上限:大小/扩展名/行数(拒绝服务防护)。 */
class ImportGuardTest {

    private static MockMultipartFile xlsxOfSize(long size) {
        return new MockMultipartFile("file", "import.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", new byte[(int) size]);
    }

    @Test
    void checkFile_normalXlsx_passes() {
        assertDoesNotThrow(() -> ImportGuard.checkFile(xlsxOfSize(1024)));
    }

    @Test
    void checkFile_empty_rejected() {
        var empty = xlsxOfSize(0);
        assertThrows(BusinessException.class, () -> ImportGuard.checkFile(empty),
                "空文件拒绝(与原口径一致)");
    }

    @Test
    void checkFile_wrongExtension_rejected() {
        MockMultipartFile csv = new MockMultipartFile("file", "import.csv", "text/csv", new byte[10]);
        assertThrows(BusinessException.class, () -> ImportGuard.checkFile(csv));
    }

    @Test
    void checkFile_overSize_rejected() {
        var oversized = xlsxOfSize(ImportGuard.MAX_IMPORT_FILE_BYTES + 1);
        BusinessException ex = assertThrows(BusinessException.class,
                () -> ImportGuard.checkFile(oversized));
        assertTrue(ex.getMessage().contains("5MB"), "超限提示须含上限说明: " + ex.getMessage());
    }

    @Test
    void checkRow_atLimit_passes_overLimit_throws() {
        assertDoesNotThrow(() -> ImportGuard.checkRow(ImportGuard.MAX_IMPORT_ROWS));
        BusinessException ex = assertThrows(BusinessException.class,
                () -> ImportGuard.checkRow(ImportGuard.MAX_IMPORT_ROWS + 1));
        assertTrue(ex.getMessage().contains("5000"));
    }

    // ==================== 【DEPENDENCY-CI-SCAN-DELTA-20261216】整份文件读不出来时回给用户的那一句话 ====================

    /** 解析库抛出来的异常：换成一句说人话的，不带异常类名、不带服务器上的路径 */
    @Test
    void unreadable_parserException_becomesOneClearSentence_withoutClassNamesOrPaths() {
        Exception thrown = new cn.idev.excel.exception.ExcelAnalysisException(
                new org.apache.poi.openxml4j.exceptions.InvalidFormatException(
                        "Can't open the specified file: '/var/folders/tomcat/excache/4262/x.xlsx'"));

        BusinessException ex = ImportGuard.unreadable(thrown);

        assertEquals(ImportGuard.UNREADABLE_MESSAGE, ex.getMessage());
        assertFalse(ex.getMessage().contains("org.apache"), "不露异常类名: " + ex.getMessage());
        assertFalse(ex.getMessage().contains("/var/"), "不露服务器路径: " + ex.getMessage());
    }

    /** 我们自己抛的业务异常（例如行数超限）：照旧带上「文件读取失败: 」的前缀，和换库之前一字不差 */
    @Test
    void unreadable_ourOwnBusinessException_keepsItsMessage_withTheUsualPrefix() {
        BusinessException ex = ImportGuard.unreadable(
                new BusinessException("导入数据超过 5000 行上限，请拆分后分批导入"));
        assertEquals("文件读取失败: 导入数据超过 5000 行上限，请拆分后分批导入", ex.getMessage());
    }

    /** 业务异常被解析库包了一层：顺着原因链找得到 */
    @Test
    void unreadable_businessExceptionWrappedByTheReader_isFoundThroughTheCauseChain() {
        Exception wrapped = new RuntimeException("read failed",
                new RuntimeException("inner", new BusinessException("行数超限")));
        assertEquals("文件读取失败: 行数超限", ImportGuard.unreadable(wrapped).getMessage());
    }

    /** 原因链绕成环：不会转不出来，按「读不出来」处理 */
    @Test
    void unreadable_causeCycle_terminates_asUnreadable() {
        java.io.IOException a = new java.io.IOException("a");
        java.io.IOException b = new java.io.IOException("b", a);
        a.initCause(b);
        assertEquals(ImportGuard.UNREADABLE_MESSAGE, ImportGuard.unreadable(a).getMessage());
    }
}
