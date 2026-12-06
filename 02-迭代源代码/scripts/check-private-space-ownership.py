#!/usr/bin/env python3
"""【DEC-020 用户裁决 2026-11-27，落地 2026-12-06】私人空间只属于本人——机器防复发契约。

裁决: private 是个人空间、仅个人；admin 不看他人 private 内容；上级链不可读。
它取代 2026-11-14 拍板 A 的「本人 ∪ 上级链 ∪ 例外授权」。旧口径在代码里活了三周
（admin 旁路、上级链放行、私人列表并下属集），人工巡检没发现，靠 12-01 三轴审计才报出，
所以立此契约：谁把这几处顺序倒回去、或把下属集加回来，门禁直接红。

判定（对真实文件，只读）:
  C1 判定入口先于 admin: FolderPermissionService.check / checkFile 里「别人的私人夹/私人文件 → 拒」
     必须排在 isAdmin 旁路之前——顺序一倒，admin 对别人的私人空间又全通了。
  C2 按钮视图同口径: permsFor / permsForFiles / permsForBatch / folderActionsForBatch
     各自先过私人判定，再走 admin / 上级链 / 授权（否则树里看得见、点进去 403）。
  C3 下属集不复活: 权限与查询两个服务里不得再出现 subordinateUserIds
     （私人列表「本人 ∪ 下属」的唯一来源）。
  C4 私人列表不认授权: FileQueryService 组装私人空间条件的四个方法体内不得出现
     授权覆盖夹 / 上级链 / 组织矩阵（它们对别人的私人文件一律不参与）。
  C5 配置面不留「配了不生效」: FolderTypeDefaultService 保存与续期对私人空间直接报错；
     FileGrantService 的目标校验里 ALLOW 指向私人空间要拒。
  C6 配置界面不再提供私人空间: 文件权限面板没有「整个私人空间」选项、空间分区不含私人、
     定向夹下拉不加载私人夹。

负例自证: --self-test 用「拍板 A 旧逻辑」的合成片段必须六类逐条检出，新逻辑零误报。
"""
from __future__ import annotations
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
BE = ROOT / 'aigicrm-backend' / 'src' / 'main' / 'java' / 'com' / 'aigicrm' / 'module' / 'file' / 'service'
PERM_FILE = BE / 'FolderPermissionService.java'
QUERY_FILE = BE / 'FileQueryService.java'
TYPE_DEFAULT_FILE = BE / 'FolderTypeDefaultService.java'
GRANT_FILE = BE / 'FileGrantService.java'
PANEL_FILE = ROOT / 'aigicrm-ui' / 'src' / 'views' / 'system' / 'FileSpaceDefaults.vue'

ADMIN_LINE = 'if (SecurityUtils.isAdmin())'
# C1: 判定入口 (方法签名, 必须存在的私人判定语句)
ENTRY_GUARDS = [
    ('public boolean check(Long folderId', 'if (isOthersPrivateFolder(folder, userId)) return false;'),
    ('public boolean checkFile(Long fileId', 'if (isOthersPrivateFile(file, userId, ref)) return false;'),
]
# C2: 按钮视图 (方法签名) —— 私人判定须在 admin 旁路之前
VIEW_METHODS = [
    'public List<String> permsFor(Long folderId',
    'public Map<Long, List<String>> permsForFiles(',
    'public Map<Long, List<String>> permsForBatch(',
    'public Map<Long, List<String>> folderActionsForBatch(',
]
# C4: 私人空间列表条件的组装方法——不得出现这些通道
PRIVATE_LIST_METHODS = [
    'private void applyNoVisibleFolderBranch(',
    'private void applyPrivateMixedBranch(',
    'private void applyPrivateFileLevelFilter(',
    'private void applyPrivateLevelAnd(',
]
FORBIDDEN_IN_PRIVATE_LIST = ['grantCovers', 'subordinate', 'matrixSet', 'matrixDeptSet', 'isManagerChain']


def read(p: Path) -> str:
    try:
        return p.read_text(encoding='utf-8')
    except OSError as e:
        print(f'FAIL: 无法读取 {p}: {e}', file=sys.stderr)
        sys.exit(2)


def method_body(text: str, signature: str) -> str | None:
    """从方法签名起，到第一个「换行 + 4 空格 + }」（类成员方法的收尾）为止。找不到签名返回 None。"""
    i = text.find(signature)
    if i < 0:
        return None
    end = text.find('\n    }', i)
    return text[i:] if end < 0 else text[i:end]


def guard_index(body: str) -> int:
    """方法体里第一处私人判定（夹或文件）的下标；没有返回 -1。"""
    hits = [k for k in (body.find('isOthersPrivateFolder('), body.find('isOthersPrivateFile(')) if k >= 0]
    return min(hits) if hits else -1


def issues(perm: str, query: str, type_default: str, grant: str, panel: str, label: str = '真实文件') -> list[str]:
    """返回违规列表。真实文件与合成负例共用同一组断言（负例自证同源）。"""
    out: list[str] = []

    # C1 判定入口
    for sig, guard in ENTRY_GUARDS:
        body = method_body(perm, sig)
        if body is None:
            out.append(f'[{label}] C1 找不到方法 {sig}（结构变更? 同步本契约）')
            continue
        g = body.find(guard)
        a = body.find(ADMIN_LINE)
        if g < 0:
            out.append(f'[{label}] C1 {sig} 缺「别人的私人对象先拒」: {guard}')
        elif a >= 0 and g > a:
            out.append(f'[{label}] C1 {sig} 的私人判定排在 admin 旁路之后——admin 又能进别人的私人空间')

    # C2 按钮视图
    for sig in VIEW_METHODS:
        body = method_body(perm, sig)
        if body is None:
            out.append(f'[{label}] C2 找不到方法 {sig}（结构变更? 同步本契约）')
            continue
        g = guard_index(body)
        a = body.find(ADMIN_LINE)
        if g < 0:
            out.append(f'[{label}] C2 {sig} 缺私人判定（admin/上级链/授权会点亮别人私人空间的按钮）')
        elif a >= 0 and g > a:
            out.append(f'[{label}] C2 {sig} 的私人判定排在 admin 旁路之后')

    # C3 下属集
    for name, text in (('FolderPermissionService', perm), ('FileQueryService', query)):
        if 'subordinateUserIds' in text:
            out.append(f'[{label}] C3 {name} 又出现 subordinateUserIds（私人列表并下属集）')

    # C4 私人列表不认授权/上级链/矩阵
    for sig in PRIVATE_LIST_METHODS:
        body = method_body(query, sig)
        if body is None:
            out.append(f'[{label}] C4 找不到方法 {sig}（结构变更? 同步本契约）')
            continue
        for token in FORBIDDEN_IN_PRIVATE_LIST:
            if token in body:
                out.append(f'[{label}] C4 {sig} 里出现 {token}（别人的私人文件不走这条通道）')

    # C5 配置面
    shape = method_body(type_default, 'private void validateGrantShape(')
    if shape is None:
        out.append(f'[{label}] C5 找不到 FolderTypeDefaultService.validateGrantShape（结构变更?）')
    else:
        m = shape.find('MSG_PRIVATE_NOT_GRANTABLE')
        t = shape.find('TYPES.contains(folderType)')
        if m < 0:
            out.append(f'[{label}] C5 保存授权未拒绝私人空间')
        elif 0 <= t < m:
            out.append(f'[{label}] C5 保存授权对私人空间报的是词表错误而不是裁决口径（判定顺序反了）')
    renew = method_body(type_default, 'public void renewGrant(')
    if renew is None:
        out.append(f'[{label}] C5 找不到 FolderTypeDefaultService.renewGrant（结构变更?）')
    elif 'MSG_PRIVATE_NOT_GRANTABLE' not in renew:
        out.append(f'[{label}] C5 续期未拒绝私人空间的旧行')
    target = method_body(grant, 'private void validateTarget(')
    if target is None:
        out.append(f'[{label}] C5 找不到 FileGrantService.validateTarget（结构变更?）')
    elif 'targetsPrivateSpace(' not in target or 'LIT_ALLOW.equalsIgnoreCase(g.getEffect())' not in target:
        out.append(f'[{label}] C5 统一授权未拒绝「ALLOW 指向私人空间」')

    # C6 配置界面（按「选项元素」判, 不按文案判——注释里提到这句话不算复活）
    if re.search(r'<(?:el-radio-button|el-radio|el-option)\b[^>]*value="private"', panel):
        out.append(f'[{label}] C6 文件权限面板又提供私人空间授权选项')
    types_block = re.search(r'const TYPES = \[(.*?)\n\]', panel, re.S)
    if types_block is None:
        out.append(f'[{label}] C6 找不到文件权限面板的空间分区 TYPES（结构变更?）')
    elif "value: 'private'" in types_block.group(1):
        out.append(f'[{label}] C6 文件权限面板的空间分区里还有私人空间')
    if "getFolderTree('private')" in panel:
        out.append(f'[{label}] C6 文件权限面板的定向夹下拉又去加载私人夹')
    return out


def main() -> int:
    if '--self-test' in sys.argv:
        return self_test()
    found = issues(read(PERM_FILE), read(QUERY_FILE), read(TYPE_DEFAULT_FILE), read(GRANT_FILE), read(PANEL_FILE))
    if found:
        print('FAIL: 私人空间只属于本人（DEC-020）契约违例:', file=sys.stderr)
        for i in found:
            print(f'  {i}', file=sys.stderr)
        print('处置: 别人的私人夹/私人文件只属于夹主/上传者——admin、上级链、组织档位、权限中心配的授权都不参与；', file=sys.stderr)
        print('      唯一对外通路是上传者本人主动分享。依据 03-阶段/06-测试/02-证据/PERMISSION-DECISIONS-20261127.md §2。', file=sys.stderr)
        return 1
    print('PASS: 私人空间只属于本人（判定入口先于 admin / 按钮视图同口径 / 无下属集 / 私人列表不认授权 / 配置面不留失效行）')
    return 0


def self_test() -> int:
    """负例自证: 「拍板 A 旧逻辑」合成片段六类逐条检出；新逻辑零误报。"""
    old_perm = (
        '    public boolean check(Long folderId, String action, Long userId) {\n'
        '        if (folderId == null || userId == null) return false;\n'
        '        if (SecurityUtils.isAdmin()) return adminActionAllowed(action);\n'
        '        BizFileFolder folder = folderMapper.selectById(folderId);\n'
        '    }\n'
        '    public boolean checkFile(Long fileId, String action, Long userId) {\n'
        '        if (fileId == null || userId == null) return false;\n'
        '        if (SecurityUtils.isAdmin()) return adminActionAllowed(action);\n'
        '        if (isManagerChain(userId, file.getUploaderId())) return true;\n'
        '    }\n'
        '    public List<String> permsFor(Long folderId, Long userId) {\n'
        '        if (SecurityUtils.isAdmin()) return adminFolderPerms();\n'
        '    }\n'
        '    public Map<Long, List<String>> permsForFiles(Collection<BizFile> files, Long userId) {\n'
        '        if (SecurityUtils.isAdmin()) {\n'
        '            return result;\n'
        '        }\n'
        '    }\n'
        '    public Map<Long, List<String>> permsForBatch(Collection<BizFileFolder> folders, Long userId) {\n'
        '        if (SecurityUtils.isAdmin()) {\n'
        '            return result;\n'
        '        }\n'
        '    }\n'
        '    public Map<Long, List<String>> folderActionsForBatch(Collection<BizFileFolder> folders, Long userId) {\n'
        '        return result;\n'
        '    }\n'
    )
    old_query = (
        '    private void applyNoVisibleFolderBranch(LambdaQueryWrapper<BizFile> wrapper, String scope, Long userId) {\n'
        '        java.util.Set<Long> subs = folderPermissionService.subordinateUserIds(userId);\n'
        '    }\n'
        '    private void applyPrivateMixedBranch(LambdaQueryWrapper<BizFile> wrapper, Long userId, Set<Long> visibleIds) {\n'
        '        java.util.Set<Long> subs = folderPermissionService.subordinateUserIds(userId);\n'
        '    }\n'
        '    private void applyPrivateFileLevelFilter(LambdaQueryWrapper<BizFile> wrapper, List<BizFileFolder> folders,\n'
        '                                             Set<Long> visibleIds, Long userId) {\n'
        '        java.util.Set<Long> grantCovered = grantCoveredFolderIds(folders, userId);\n'
        '    }\n'
        '    private void applyPrivateLevelAnd(LambdaQueryWrapper<BizFile> w, java.util.List<Long> owners,\n'
        '                                      java.util.Set<Long> grantCovered, Set<Long> visibleIds) {\n'
        '        w.in(BizFile::getUploaderId, owners);\n'
        '    }\n'
    )
    old_type_default = (
        '    private void validateGrantShape(String folderType, String objectType, Long folderId) {\n'
        '        if (!TYPES.contains(folderType)) throw new BusinessException("不支持的文件夹类型");\n'
        '    }\n'
        '    public void renewGrant(Long id, LocalDateTime expiresAt) {\n'
        '        g.setExpiresAt(expiresAt);\n'
        '    }\n'
    )
    old_grant = (
        '    private void validateTarget(BizFileGrant g) {\n'
        '        if (fileMapper.selectById(g.getObjectId()) == null) throw new BusinessException("目标文件不存在");\n'
        '    }\n'
    )
    old_panel = (
        "<el-radio-button value=\"private\">整个私人空间</el-radio-button>\n"
        "const TYPES = [\n  { value: 'public' },\n  { value: 'private' },\n]\n"
        "walk((await getFolderTree('private')).data || [], 'private')\n"
    )
    old = issues(old_perm, old_query, old_type_default, old_grant, old_panel, '负例-拍板A旧逻辑')
    by_class = {i.split('] ')[1].split(' ')[0] for i in old}
    missing = [c for c in ('C1', 'C2', 'C3', 'C4', 'C5', 'C6') if c not in by_class]
    if missing:
        print(f'FAIL: 负例自证未检出旧逻辑的 {missing}:', file=sys.stderr)
        for i in old:
            print(f'  {i}', file=sys.stderr)
        return 1

    new_perm = (
        '    public boolean check(Long folderId, String action, Long userId) {\n'
        '        BizFileFolder folder = folderMapper.selectById(folderId);\n'
        '        if (isOthersPrivateFolder(folder, userId)) return false;\n'
        '        if (SecurityUtils.isAdmin()) return adminActionAllowed(action);\n'
        '    }\n'
        '    public boolean checkFile(Long fileId, String action, Long userId) {\n'
        '        BizFile file = fileMapper.selectById(fileId);\n'
        '        if (isOthersPrivateFile(file, userId, ref)) return false;\n'
        '        if (SecurityUtils.isAdmin()) return adminActionAllowed(action);\n'
        '    }\n'
        '    public List<String> permsFor(Long folderId, Long userId) {\n'
        '        if (isOthersPrivateFolder(folder, userId)) return List.of();\n'
        '        if (SecurityUtils.isAdmin()) return adminFolderPerms();\n'
        '    }\n'
        '    public Map<Long, List<String>> permsForFiles(Collection<BizFile> files, Long userId) {\n'
        '        if (isOthersPrivateFile(f, userId, ref)) result.put(f.getId(), List.of());\n'
        '        if (SecurityUtils.isAdmin()) {\n'
        '            return result;\n'
        '        }\n'
        '    }\n'
        '    public Map<Long, List<String>> permsForBatch(Collection<BizFileFolder> folders, Long userId) {\n'
        '        if (isOthersPrivateFolder(f, userId)) result.put(f.getId(), List.of());\n'
        '        if (SecurityUtils.isAdmin()) {\n'
        '            return result;\n'
        '        }\n'
        '    }\n'
        '    public Map<Long, List<String>> folderActionsForBatch(Collection<BizFileFolder> folders, Long userId) {\n'
        '        if (isOthersPrivateFolder(folder, userId)) {\n'
        '            continue;\n'
        '        }\n'
        '    }\n'
    )
    new_query = (
        '    private void applyNoVisibleFolderBranch(LambdaQueryWrapper<BizFile> wrapper, String scope, Long userId) {\n'
        '        wrapper.isNull(BizFile::getFolderId).eq(BizFile::getUploaderId, userId);\n'
        '    }\n'
        '    private void applyPrivateMixedBranch(LambdaQueryWrapper<BizFile> wrapper, Long userId, Set<Long> visibleIds) {\n'
        '        wrapper.and(w -> w.isNull(BizFile::getFolderId).eq(BizFile::getUploaderId, userId));\n'
        '    }\n'
        '    private void applyPrivateFileLevelFilter(LambdaQueryWrapper<BizFile> wrapper, Set<Long> visibleIds, Long userId) {\n'
        '        wrapper.and(w -> applyPrivateLevelAnd(w, userId, visibleIds));\n'
        '    }\n'
        '    private void applyPrivateLevelAnd(LambdaQueryWrapper<BizFile> w, Long userId, Set<Long> visibleIds) {\n'
        '        w.eq(BizFile::getUploaderId, userId);\n'
        '    }\n'
    )
    new_type_default = (
        '    private void validateGrantShape(String folderType, String objectType, Long folderId) {\n'
        '        if (TYPE_PRIVATE.equals(folderType)) throw new BusinessException(MSG_PRIVATE_NOT_GRANTABLE);\n'
        '        if (!TYPES.contains(folderType)) throw new BusinessException("不支持的文件夹类型");\n'
        '    }\n'
        '    public void renewGrant(Long id, LocalDateTime expiresAt) {\n'
        '        throw new BusinessException(MSG_PRIVATE_NOT_GRANTABLE);\n'
        '    }\n'
    )
    new_grant = (
        '    private void validateTarget(BizFileGrant g) {\n'
        '        if (LIT_ALLOW.equalsIgnoreCase(g.getEffect()) && targetsPrivateSpace(g, cache, cache)) {\n'
        '            throw new BusinessException("x");\n'
        '        }\n'
        '    }\n'
    )
    new_panel = (
        "<el-radio-button value=\"public\">整个公共空间</el-radio-button>\n"
        "const TYPES = [\n  { value: 'public' },\n  { value: 'incentive' },\n]\n"
        "walk((await getFolderTree('public')).data || [], 'public')\n"
    )
    fresh = issues(new_perm, new_query, new_type_default, new_grant, new_panel, '负例-新逻辑')
    if fresh:
        print('FAIL: 负例自证对新逻辑误报:', file=sys.stderr)
        for i in fresh:
            print(f'  {i}', file=sys.stderr)
        return 1

    # 回归形态: 判定语句都还在, 只是有人把 admin 旁路挪到了私人判定前面(最可能的手滑)
    swapped_perm = (
        '    public boolean check(Long folderId, String action, Long userId) {\n'
        '        BizFileFolder folder = folderMapper.selectById(folderId);\n'
        '        if (SecurityUtils.isAdmin()) return adminActionAllowed(action);\n'
        '        if (isOthersPrivateFolder(folder, userId)) return false;\n'
        '    }\n'
        '    public boolean checkFile(Long fileId, String action, Long userId) {\n'
        '        BizFile file = fileMapper.selectById(fileId);\n'
        '        if (SecurityUtils.isAdmin()) return adminActionAllowed(action);\n'
        '        if (isOthersPrivateFile(file, userId, ref)) return false;\n'
        '    }\n'
        '    public List<String> permsFor(Long folderId, Long userId) {\n'
        '        if (SecurityUtils.isAdmin()) return adminFolderPerms();\n'
        '        if (isOthersPrivateFolder(folder, userId)) return List.of();\n'
        '    }\n'
        '    public Map<Long, List<String>> permsForFiles(Collection<BizFile> files, Long userId) {\n'
        '        if (SecurityUtils.isAdmin()) {\n'
        '            return result;\n'
        '        }\n'
        '        if (isOthersPrivateFile(f, userId, ref)) result.put(f.getId(), List.of());\n'
        '    }\n'
        '    public Map<Long, List<String>> permsForBatch(Collection<BizFileFolder> folders, Long userId) {\n'
        '        if (isOthersPrivateFolder(f, userId)) result.put(f.getId(), List.of());\n'
        '        if (SecurityUtils.isAdmin()) {\n'
        '            return result;\n'
        '        }\n'
        '    }\n'
        '    public Map<Long, List<String>> folderActionsForBatch(Collection<BizFileFolder> folders, Long userId) {\n'
        '        if (isOthersPrivateFolder(folder, userId)) {\n'
        '            continue;\n'
        '        }\n'
        '    }\n'
    )
    swapped = issues(swapped_perm, new_query, new_type_default, new_grant, new_panel, '负例-admin旁路前移')
    if len([i for i in swapped if 'C1' in i and '之后' in i]) < 2 or len([i for i in swapped if 'C2' in i and '之后' in i]) < 2:
        print('FAIL: 负例自证未检出「admin 旁路前移到私人判定之前」(C1/C2 顺序类):', file=sys.stderr)
        for i in swapped:
            print(f'  {i}', file=sys.stderr)
        return 1
    print('PASS: 负例自证(拍板A旧逻辑六类逐条检出, 新逻辑零误报)')
    return 0


if __name__ == '__main__':
    sys.exit(main())
