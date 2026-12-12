package com.aigicrm.module.fabushi.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.fabushi.entity.BizFabushiComment;
import com.aigicrm.module.fabushi.mapper.BizFabushiCommentMapper;
import com.aigicrm.module.file.mapper.BizFileMapper;
import com.aigicrm.module.system.service.RecycleBinService;
import com.aigicrm.security.SecurityAuditService;
import com.aigicrm.security.SecurityUser;
import com.aigicrm.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;

/**
 * 【FABUSHI-DELTA-20261212 C10 · R3】法布施评论的删除（本人或内容管理员，口径 D3）。
 *
 * <p>做法和复诵移除一样：行逻辑删除；语音评论的录音进删除人的文件回收站（{@link FabushiAudioRemoval}）；写审计（记着是谁删的）。
 * 评论之间没有回复关系（parent_comment_id 建了没接线），删一条不牵连别的。删掉的不可找回。</p>
 *
 * <p>不放进 {@code FabushiPostService}：那要给它加回收站服务的依赖，会连带改 9 个手工构造它的测试类——所以另起一个类。</p>
 */
@Service
@RequiredArgsConstructor
public class FabushiCommentService {

    private static final String TYPE_AUDIO = "audio";

    private final BizFabushiCommentMapper commentMapper;
    private final BizFileMapper fileMapper;
    private final SecurityAuditService securityAuditService;
    private final RecycleBinService recycleBinService;

    /**
     * 删一条评论。
     *
     * @param manageAllowed 当前人是超级管理员，或持内容管理权限（fabushi:content:manage）——能删别人的
     * @throws BusinessException 评论不在、或者不挂在 postId 这张内容下 → 404；不是本人又没有管理权限 → 403
     */
    @Transactional
    public Map<String, Object> removeData(Long postId, Long commentId, boolean manageAllowed) {
        SecurityUser user = SecurityUtils.getCurrentUser();
        if (user == null) {
            throw new BusinessException(401, "未登录");
        }
        BizFabushiComment row = commentMapper.selectById(commentId);
        if (row == null || !postId.equals(row.getPostId())) {
            throw new BusinessException(404, "评论不存在");
        }
        if (!user.getUserId().equals(row.getUserId()) && !manageAllowed) {
            throw new BusinessException(403, "只能删除自己的评论");
        }
        commentMapper.deleteById(commentId);
        if (TYPE_AUDIO.equals(row.getType()) && row.getAudioFileId() != null) {
            FabushiAudioRemoval.moveToRecycleBin(fileMapper, recycleBinService, row.getAudioFileId(), user.getUserId(), "语音评论删除");
        }
        securityAuditService.permissionChange("fabushi_comment_remove",
                "post:" + postId + " comment:" + commentId + " by:" + user.getUserId());
        return Map.of("id", commentId);
    }
}
