package com.aigicrm.module.system.service;

import com.aigicrm.module.file.entity.BizFolderTypeDefault;
import com.aigicrm.security.SecurityUser;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 【DEC-020 2026-12-06】权限中心「预览」里的文件授权如实标注: 私人空间的授权行运行期不生效（私人空间仅上传者本人可访问），
 * 标 {@code ineffective=true}，前端据此显示「已失效」，不再让人以为这条授权还开着。
 */
class PermCenterPrivateGrantPreviewTest {

    private BizFolderTypeDefault row(String folderType) {
        BizFolderTypeDefault g = new BizFolderTypeDefault();
        g.setObjectType("FILE");
        g.setFolderType(folderType);
        g.setSubjectType("USER");
        g.setSubjectId(5L);
        g.setPerms("view,download");
        return g;
    }

    @Test
    void fileGrantPreview_flagsPrivateRowsIneffective_publicRowsNot() {
        PermCenterService svc = new PermCenterService(null, null, null, null, null, null, null, null, null, null);
        SecurityUser target = new SecurityUser();
        target.setUserId(5L);
        target.setRealName("测试");

        Map<String, Object> privateRow = ReflectionTestUtils.invokeMethod(svc, "buildFileGrantRow",
                row("private"), target, Collections.emptyMap(), LocalDateTime.now());
        Map<String, Object> publicRow = ReflectionTestUtils.invokeMethod(svc, "buildFileGrantRow",
                row("public"), target, Collections.emptyMap(), LocalDateTime.now());

        assertEquals(true, privateRow.get("ineffective"), "私人空间的授权行 → 已失效");
        assertEquals(false, publicRow.get("ineffective"), "公共空间的授权行 → 正常");
    }
}
