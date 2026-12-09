package com.aigicrm.module.file.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.incentive.entity.BizIncentiveRecord;
import com.aigicrm.module.incentive.mapper.BizIncentiveRecordMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * 文件是否被激励记录引用（计分佐证）的判定。
 *
 * <p>S5.3 从 {@link FileService} 抽出：替换、回滚、回收站彻底删除三处都要用同一判定，
 * 抽成独立 bean 避免版本服务反向依赖 FileService。</p>
 *
 * <p>【P0 2026-12-09】查询分两步，结果与原来「整表读进内存逐条解析」相同：</p>
 * <ol>
 *   <li>数据库先筛候选行：某个槽位里含有这个文件编号的数字串，或者槽位内容不是规整的编号列表
 *       （去掉方括号后只含数字、逗号、空格）。能解析出这个编号的槽位一定过得了这一步——编号是以十进制
 *       数字写进去的，它的数字串必然是槽位内容的子串；带了别的字符的槽位则一律当候选。</li>
 *   <li>只取五个槽位列。候选行仍按原来的解析逐槽比对，最终口径不变：数据库只会多给、不会漏给，
 *       所以 19 命中 190、119 这类数字串相同但元素不同的情况在这一步被排除。</li>
 * </ol>
 * 文件引用存在 JSON 数组字符串里，没法用索引查；这一步省掉的是「整表整行读回内存再逐条解析」。
 */
@Service
@RequiredArgsConstructor
public class FileEvidenceGuard {

    /**
     * 「这个槽位可能引用了该文件」。五个槽位各一条，列名写在那一条里；文件编号是 {0}，走参数绑定，不拼进语句。
     * 列里没有索引，数据库仍要逐行看，但只有候选行会回到应用。
     */
    private static final String MAY_REFERENCE_FILE =
            "(REPLACE(REPLACE(file_id, '[', ''), ']', '') REGEXP '[^0-9, ]' OR file_id LIKE CONCAT('%', {0}, '%'))";
    private static final String MAY_REFERENCE_FILE_PRE =
            "(REPLACE(REPLACE(file_pre_id, '[', ''), ']', '') REGEXP '[^0-9, ]' OR file_pre_id LIKE CONCAT('%', {0}, '%'))";
    private static final String MAY_REFERENCE_FILE_MID =
            "(REPLACE(REPLACE(file_mid_id, '[', ''), ']', '') REGEXP '[^0-9, ]' OR file_mid_id LIKE CONCAT('%', {0}, '%'))";
    private static final String MAY_REFERENCE_FILE_POST =
            "(REPLACE(REPLACE(file_post_id, '[', ''), ']', '') REGEXP '[^0-9, ]' OR file_post_id LIKE CONCAT('%', {0}, '%'))";
    private static final String MAY_REFERENCE_FILE_TRACK =
            "(REPLACE(REPLACE(file_track_id, '[', ''), ']', '') REGEXP '[^0-9, ]' OR file_track_id LIKE CONCAT('%', {0}, '%'))";

    private final BizIncentiveRecordMapper incentiveRecordMapper;

    /** 【决策5 2026-10-18 用户裁决·佐证锁定】被任一激励记录五槽引用即禁替换/回滚。 */
    public void assertNotIncentiveEvidence(Long fileId) {
        if (isIncentiveEvidence(fileId)) {
            throw new BusinessException("该文件是激励计分佐证，不能替换；请在激励模块删除后重新上传（将重新计分）");
        }
    }

    /** 【回收站 2026-10-18】文件是否被任一激励记录五槽引用(供彻底删除守卫复用, 与替换守卫同源)。 */
    public boolean isIncentiveEvidence(Long fileId) {
        for (BizIncentiveRecord r : incentiveRecordMapper.selectList(candidatesOf(fileId))) {
            if (referencesAnySlot(r, fileId)) {
                return true;
            }
        }
        return false;
    }

    /** 候选行：五个槽位列里任何一个可能引用了这个文件。逻辑删除与集团范围的过滤仍由持久层的插件加上，与原来相同。 */
    private LambdaQueryWrapper<BizIncentiveRecord> candidatesOf(Long fileId) {
        LambdaQueryWrapper<BizIncentiveRecord> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(BizIncentiveRecord::getFileId, BizIncentiveRecord::getFilePreId,
                BizIncentiveRecord::getFileMidId, BizIncentiveRecord::getFilePostId,
                BizIncentiveRecord::getFileTrackId);
        wrapper.and(w -> w.apply(MAY_REFERENCE_FILE, fileId)
                .or().apply(MAY_REFERENCE_FILE_PRE, fileId)
                .or().apply(MAY_REFERENCE_FILE_MID, fileId)
                .or().apply(MAY_REFERENCE_FILE_POST, fileId)
                .or().apply(MAY_REFERENCE_FILE_TRACK, fileId));
        return wrapper;
    }

    /** 原判定：五个槽位各自解析成编号列表后比对。 */
    private static boolean referencesAnySlot(BizIncentiveRecord r, Long fileId) {
        return r.getFileIds().contains(fileId) || r.getFilePreIds().contains(fileId)
                || r.getFileMidIds().contains(fileId) || r.getFilePostIds().contains(fileId)
                || r.getFileTrackIds().contains(fileId);
    }
}
