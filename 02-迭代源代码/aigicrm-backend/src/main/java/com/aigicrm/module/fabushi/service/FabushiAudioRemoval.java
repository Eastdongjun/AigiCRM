package com.aigicrm.module.fabushi.service;

import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.system.service.RecycleBinService;

/**
 * 【FABUSHI-DELTA-20261212 C9】把一段录音送进文件回收站（复诵移除、语音评论删除共用）。
 *
 * <p>这一段是从 {@code FabushiRecitationService.removeData} 里原样搬出来的（纯重构，不改行为）：
 * 文件已经不在、或者已经删过的，什么都不做；否则先标删除人和时间，再翻删除标志，最后记一行回收站。</p>
 *
 * <p>不走 {@code FileMutationService.deleteFile}：法布施空间的删除要求 {@code fabushi:file:delete} 码，发起人通常没有——
 * 这里的授权由调用方（本人或内容管理员）的校验承担，文件的处理结果和删除链同口径。</p>
 */
final class FabushiAudioRemoval {

    private FabushiAudioRemoval() {
    }

    /**
     * 把一个文件软删、记进回收站。
     *
     * @param deletedBy 谁删的（录音进的是这个人的回收站）
     * @param reason    进回收站的原因，如「复诵移除」「语音评论删除」
     */
    static void moveToRecycleBin(BizFileMapper fileMapper, RecycleBinService recycleBinService,
                                 Long fileId, Long deletedBy, String reason) {
        BizFile audio = fileMapper.selectById(fileId);
        if (audio != null && (audio.getDeleted() == null || audio.getDeleted() != 1)) {
            // 先填删除人/时间再翻删除标志（与文件删除链同口径：「我的回收站」归属依赖 deleted_by）
            BizFile patch = new BizFile();
            patch.setId(audio.getId());
            patch.setDeletedAt(java.time.LocalDateTime.now());
            patch.setDeletedBy(deletedBy);
            fileMapper.updateById(patch);
            fileMapper.deleteById(audio.getId());
            recycleBinService.record("file", audio.getId(), java.util.Map.of(
                    "id", audio.getId(),
                    "fileName", String.valueOf(audio.getFileName()),
                    "fileSize", String.valueOf(audio.getFileSize()),
                    "fileScope", String.valueOf(audio.getFileScope()),
                    "uploaderId", String.valueOf(audio.getUploaderId())
            ), reason, "user");
        }
    }
}
