package com.aigicrm.module.file.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.incentive.entity.BizIncentiveRecord;
import com.aigicrm.module.incentive.mapper.BizIncentiveRecordMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.MybatisMapperBuilderAssistant;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 文件是不是激励计分佐证的判定（替换、回滚、回收站彻底删除三处共用）。
 *
 * <p>判定分两步：数据库先把「可能引用了这个文件」的行筛出来、只取五个槽位列；候选行再按原来的解析逐槽比对。
 * 这里的替身不执行 SQL，所以它验的是两件事——交给数据库的查询确实收窄了（列与条件），
 * 以及数据库交回来的候选行仍由原来的解析说了算（数字串相同不等于引用）。</p>
 */
@ExtendWith(MockitoExtension.class)
class FileEvidenceGuardTest {

    private static final Long FILE = 19L;
    private static final String LOCK_MESSAGE = "该文件是激励计分佐证，不能替换；请在激励模块删除后重新上传（将重新计分）";
    private static final List<String> SLOT_COLUMNS = List.of(
            "file_id", "file_pre_id", "file_mid_id", "file_post_id", "file_track_id");

    @Mock
    BizIncentiveRecordMapper incentiveRecordMapper;

    @InjectMocks
    FileEvidenceGuard guard;

    @BeforeAll
    static void initTableInfo() {
        if (TableInfoHelper.getTableInfo(BizIncentiveRecord.class) == null) {
            TableInfoHelper.initTableInfo(
                    new MybatisMapperBuilderAssistant(new MybatisConfiguration(), ""), BizIncentiveRecord.class);
        }
    }

    @Test
    void queryOnlyAsksForSlotColumnsOfRowsThatMayReferenceTheFile() {
        when(incentiveRecordMapper.selectList(any())).thenReturn(List.of());

        guard.isIncentiveEvidence(FILE);

        LambdaQueryWrapper<BizIncentiveRecord> query = capturedQuery();
        assertEquals(String.join(",", SLOT_COLUMNS), query.getSqlSelect(),
                "只取五个槽位列，不把整行读回来");
        String where = query.getSqlSegment();
        for (String column : SLOT_COLUMNS) {
            assertTrue(where.contains("REPLACE(REPLACE(" + column + ", '[', ''), ']', '') REGEXP '[^0-9, ]'"),
                    column + "：内容不是规整的编号列表时要当候选");
            assertTrue(where.contains(column + " LIKE CONCAT('%', #{ew.paramNameValuePairs.MPGENVAL"),
                    column + "：内容里含这个编号的数字串时要当候选");
        }
        assertEquals(5, query.getParamNameValuePairs().values().stream().filter(FILE::equals).count(),
                "文件编号走参数绑定，五个槽位各一个");
        assertFalse(where.contains(String.valueOf(FILE)), "文件编号不拼进语句文本");
    }

    @Test
    void returnsTrueWhenAnySlotHoldsTheFile() {
        // 五个槽位各验一次；两种存法：现在的 JSON 数组，旧版的逗号串
        List<String[]> slotsPerSlot = List.of(
                new String[]{"[19]", null, null, null, null},
                new String[]{null, "7,19", null, null, null},
                new String[]{null, null, "[ 12 , 19 ]", null, null},
                new String[]{null, null, null, "[119,19]", null},
                new String[]{null, null, null, null, "[190,19]"});
        for (String[] slots : slotsPerSlot) {
            when(incentiveRecordMapper.selectList(any())).thenReturn(List.of(aRecord(slots)));
            assertTrue(guard.isIncentiveEvidence(FILE), Arrays.toString(slots));
        }
    }

    @Test
    void sharingDigitsWithTheFileIdIsNotAReference() {
        // 数据库按「含 19 这个数字串」筛出来的行，元素里没有 19 就不算引用
        when(incentiveRecordMapper.selectList(any())).thenReturn(List.of(
                aRecord("[190]"), aRecord("[119]"), aRecord("[9]"), aRecord("[109]"), aRecord("[1900,910]")));
        assertFalse(guard.isIncentiveEvidence(FILE));
    }

    @Test
    void malformedSlotsHandedOverAsCandidatesAreNotReferences() {
        // 内容不是规整的编号列表时数据库会把它交回来；解析不出编号的槽位不算引用
        when(incentiveRecordMapper.selectList(any())).thenReturn(List.of(
                aRecord("[\"19\"]"), aRecord("19,x"), aRecord("abc"), aRecord("[[19]"), aRecord(" ")));
        assertFalse(guard.isIncentiveEvidence(FILE));
    }

    @Test
    void returnsFalseWhenNoRecordHoldsTheFile() {
        when(incentiveRecordMapper.selectList(any())).thenReturn(List.of());

        assertFalse(guard.isIncentiveEvidence(FILE));
    }

    @Test
    void replaceIsRefusedWithTheEvidenceLockMessage() {
        when(incentiveRecordMapper.selectList(any())).thenReturn(List.of(aRecord("[19]")));

        BusinessException ex = assertThrows(BusinessException.class, () -> guard.assertNotIncentiveEvidence(FILE));

        assertEquals(LOCK_MESSAGE, ex.getMessage());
    }

    @Test
    void replaceIsAllowedWhenTheFileIsNotEvidence() {
        when(incentiveRecordMapper.selectList(any())).thenReturn(List.of());

        assertDoesNotThrow(() -> guard.assertNotIncentiveEvidence(FILE));
    }

    private LambdaQueryWrapper<BizIncentiveRecord> capturedQuery() {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<LambdaQueryWrapper<BizIncentiveRecord>> captor = ArgumentCaptor.forClass(LambdaQueryWrapper.class);
        verify(incentiveRecordMapper).selectList(captor.capture());
        return captor.getValue();
    }

    /** 一条激励记录，槽位里存的是应用写进去的原始字符串；依次是 fileId / filePreId / fileMidId / filePostId / fileTrackId，
     *  没给到的槽位留空 */
    private static BizIncentiveRecord aRecord(String... slots) {
        BizIncentiveRecord r = new BizIncentiveRecord();
        r.setFileId(slot(slots, 0));
        r.setFilePreId(slot(slots, 1));
        r.setFileMidId(slot(slots, 2));
        r.setFilePostId(slot(slots, 3));
        r.setFileTrackId(slot(slots, 4));
        return r;
    }

    private static String slot(String[] slots, int index) {
        return index < slots.length ? slots[index] : null;
    }
}
