package com.aigicrm.common.scope;

import com.aigicrm.common.enums.DataScopeType;
import com.aigicrm.security.SecurityUser;

import java.util.List;
import java.util.Optional;

/**
 * 文件授权「相对范围」的档位命中判定——文件域新旧两套授权表共用这一处
 * （{@code FileGrantService} 的新表引擎与 {@code FolderPermissionService} 的旧表判定），逐口径一致。
 *
 * <p>【PERM-SCOPE-DELTA-20261206 R1】文件授权数据范围从经典 4 档放开到全部档位后的口径：</p>
 * <ul>
 *   <li>空 / all：不限，命中；</li>
 *   <li>以人为锚的三档（仅本人 / 本人及直接下级 / 本人及下级）：恒按<b>上传人</b>（文件夹按属主）判定，
 *       与对象是否在文件夹里无关——若沿用"先走部门集"，「本人及下级」会变成"本人部门 + 下级所在部门里的所有文件"，
 *       同部门但不是下级的同事的文件也会被命中；</li>
 *   <li>组织类档位（本大区 / 本办事处 / 本部门 的"本级""及以下"、自定义组织）：对象有归属组织 → 该档部门集含此组织；
 *       没有归属组织（不在文件夹里的文件）→ 该档人员集含上传人（存量 region/office/dept 的口径不变）；</li>
 *   <li>自定义组织：按查看人的组织集合（个人在用户管理勾的、或其角色在权限中心勾的）；<b>没勾组织 → 不命中</b>
 *       （此前两处不一致：夹内对象不命中、无夹文件退化成"本人上传的命中"）；</li>
 *   <li>未知档位码、解析器缺席、目标既无组织也无上传人：一律不命中（fail-closed）。</li>
 * </ul>
 */
public final class FileScopeLevels {

    private FileScopeLevels() {
    }

    /**
     * @param resolver        范围解析器（可为 null：缺席时除"不限/仅本人"外一律不命中）
     * @param user            当前查看人
     * @param level           授权行上的档位码
     * @param targetOrgId     目标对象的归属组织（夹内对象 / 文件的组织）；可为 null
     * @param targetUploaderId 目标对象的上传人 / 属主；可为 null
     */
    public static boolean covers(OrgScopeResolver resolver, SecurityUser user, String level,
                                 Long targetOrgId, Long targetUploaderId) {
        if (level == null || level.isBlank() || ModuleScopeModels.FILE_SCOPE_LEVEL_ALL.equals(level)) return true;
        if (user == null) return false;
        DataScopeType tier = DataScopeType.fromCode(level);
        if (tier == DataScopeType.SELF && !DataScopeType.SELF.getCode().equals(level)) return false; // 未知档位码
        if (tier == DataScopeType.SELF) {
            return targetUploaderId != null && targetUploaderId.equals(user.getUserId());
        }
        if (resolver == null) return false; // 解析器缺席 fail-closed
        if (tier == DataScopeType.CUSTOM) {
            // 自定义组织没勾组织: 两处口径统一为不命中(基础可见范围那边才保留"退化成仅本人"的兜底)
            List<Long> orgSet = resolver.resolveDeptScope(user, level);
            if (orgSet == null || orgSet.isEmpty()) return false;
        }
        if (!tier.isAnchorOptional()) {
            // 以人为锚的档位: 按上传人, 解析不出人员集就不命中
            if (targetUploaderId == null) return false;
            Optional<List<Long>> users = resolver.resolveScope(user, level);
            return users.isPresent() && users.get().contains(targetUploaderId);
        }
        if (targetOrgId != null) {
            // resolver 返回 null=不限制, 放行(与授权"不限"语义一致; 2026-11-10 C 区验收口径)
            List<Long> depts = resolver.resolveDeptScope(user, level);
            return depts == null || depts.contains(targetOrgId);
        }
        if (targetUploaderId != null) {
            Optional<List<Long>> users = resolver.resolveScope(user, level);
            return users.isEmpty() || users.get().contains(targetUploaderId);
        }
        return false;
    }
}
