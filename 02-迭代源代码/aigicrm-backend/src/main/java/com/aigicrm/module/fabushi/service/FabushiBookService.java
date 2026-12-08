package com.aigicrm.module.fabushi.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.fabushi.FabushiScopeType;
import com.aigicrm.module.fabushi.entity.BizFabushiBook;
import com.aigicrm.module.fabushi.mapper.BizFabushiBookMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiPostMapper;
import com.aigicrm.module.fabushi.mapper.BizFabushiRecitationMapper;
import com.aigicrm.module.fabushi.entity.BizFabushiPost;
import com.aigicrm.module.fabushi.entity.BizFabushiRecitation;
import com.aigicrm.module.system.entity.SysDictData;
import com.aigicrm.module.system.entity.SysUser;
import com.aigicrm.module.system.mapper.SysUserMapper;
import com.aigicrm.module.system.service.SysDictService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 法布施书目服务(一期 2026-11-15): 人人提交(pending) + admin 审核制(需求 A2 防泛滥)。
 * 类别校验走字典 fabushi_category(字典驱动裁决: admin 在字典管理改类别, 停用不删内容)。
 */
@Service
@RequiredArgsConstructor
public class FabushiBookService {
    // P0-5 batch A: duplicated string literals (Sonar java:S1192)
    private static final String LIT_BOOK = "book:";
    private static final String LIT_APPROVED = "approved";
    /** 统一回收站台账 biz_type（与 RecycleService 书目回收端点同码）。 */
    private static final String LIT_RECYCLE_BOOK = "fabushi_book";
    private static final String LIT_CATEGORY_CODE = "categoryCode";
    private static final String LIT_TITLE = "title";
    private static final String LIT_STATUS = "status";
    /** 【D19 切片 7】版式标记白名单，与前端 FABUSHI_LAYOUT_TYPES 同源口径。 */
    private static final String LAYOUT_TEXT = "text";
    private static final String LAYOUT_SCAN = "scan";


    private final BizFabushiBookMapper bookMapper;
    private final BizFabushiPostMapper postMapper;
    /** 【P1 2026-11-23】书目复诵总数（右栏推荐卡「复诵 N」）。 */
    private final BizFabushiRecitationMapper recitationMapper;
    private final com.aigicrm.module.file.mapper.BizFileMapper fileMapper;
    private final SysUserMapper userMapper;
    private final SysDictService dictService;
    private final com.aigicrm.security.SecurityAuditService securityAuditService;
    /** 【FILE-FABU-FOLDER-001】法布施系统夹解析(书籍夹校验)。构造注入(S6813 裁决, 旧测试同步解锁)。 */
    private final com.aigicrm.module.file.service.FabushiFolderService fabushiFolderService;
    /** 【D15/回收站 2026-11-23】软删同步写统一回收站台账（best-effort，不阻断主表删除）。 */
    private final com.aigicrm.module.system.service.RecycleBinService recycleBinService;

    /** 挂载 PDF 大小上限: 与前端文案一致(挂载电子书 PDF「≤100MB」, book.vue)。 */
    static final long MAX_PDF_BYTES = 100L * 1024 * 1024;
    /** file_type 存储口径 = 扩展名大写(FileService 上传时 toUpperCase), 无扩展名=空串。 */
    private static final String FILE_TYPE_PDF = "PDF";

    /** 提交人/类别名联显(字典 label + sys_user real_name)。 */
    private void fillDisplay(List<BizFabushiBook> books) {
        if (books.isEmpty()) {
            return;
        }
        Map<String, String> catNames = dictService.listDataByCode(FabushiStatsService.DICT_FABUSHI_CATEGORY).stream()
                .collect(Collectors.toMap(SysDictData::getDictValue, SysDictData::getDictLabel, (a, b) -> a));
        Set<Long> userIds = books.stream().map(BizFabushiBook::getCreatedBy).collect(Collectors.toSet());
        Map<Long, String> userNames = userMapper.selectByIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, SysUser::getRealName, (a, b) -> a));
        for (BizFabushiBook b : books) {
            b.setCategoryName(catNames.get(b.getCategoryCode()));
            b.setSubmitterName(userNames.get(b.getCreatedBy()));
        }
        List<BizFabushiPost> posts = postMapper.selectList(new LambdaQueryWrapper<BizFabushiPost>()
                .in(BizFabushiPost::getBookId, books.stream().map(BizFabushiBook::getId).toList())
                .isNotNull(BizFabushiPost::getBookId)
                .eq(BizFabushiPost::getStatus, "published"));
        Map<Long, List<BizFabushiPost>> byBook = posts.stream().collect(Collectors.groupingBy(BizFabushiPost::getBookId));
        // 【P1 2026-11-23】复诵总次数：一次 in 查询按 postId 分组，避免逐书 N+1。
        Map<Long, Long> reciteByPost = posts.isEmpty() ? java.util.Collections.emptyMap()
                : recitationMapper.selectList(new LambdaQueryWrapper<BizFabushiRecitation>()
                        .in(BizFabushiRecitation::getPostId, posts.stream().map(BizFabushiPost::getId).toList()))
                .stream().collect(Collectors.groupingBy(BizFabushiRecitation::getPostId, Collectors.counting()));
        for (BizFabushiBook b : books) {
            List<BizFabushiPost> items = byBook.getOrDefault(b.getId(), List.of());
            b.setPostCount((long) items.size());
            // 【P2 2026-11-23】参与人数 = 去重作者数（不是条数）；按书浏览左栏「8 人」与排序依据。
            b.setMemberCount(items.stream().map(BizFabushiPost::getUserId)
                    .filter(java.util.Objects::nonNull).distinct().count());
            // 【P1 2026-11-23】三类型条数 + 复诵总数（原型右栏「诵读 N · 随施 N · 再读 N 人 · 复诵 N」）。
            long songdu = items.stream().filter(p -> FabushiScopeType.SONGDU.getCode().equals(p.getScopeType())).count();
            long suishi = items.stream().filter(p -> FabushiScopeType.SUISHI.getCode().equals(p.getScopeType())).count();
            long zaidu = items.stream().filter(p -> FabushiScopeType.ZAIDU.getCode().equals(p.getScopeType())).count();
            b.setSongduCount(songdu);
            b.setSuishiCount(suishi);
            b.setZaiduCount(zaidu);
            // 原型「再读 N 人」按人去重（同一人多次上传只算一人）
            b.setZaiduMemberCount(items.stream()
                    .filter(p -> FabushiScopeType.ZAIDU.getCode().equals(p.getScopeType()))
                    .map(BizFabushiPost::getUserId).filter(java.util.Objects::nonNull).distinct().count());
            b.setRecitationTotal(items.stream().mapToLong(p -> reciteByPost.getOrDefault(p.getId(), 0L)).sum());
            // 【CODE-REVIEW-20261123 R1-03】原为裸字面量 "suishi"/"songdu"，违反 FabushiScopeType
            // javadoc「双端字面量禁止另行定义」。改引用枚举，D1 再改 code 时不会静默失效。
            // 【P1 2026-11-23】直接复用上面算好的 suishi/songdu，不再各扫一遍列表。
            // 注意：heartCount/recitationCount 是**历史命名**（小程序书目页按此读「心得」「诵读」），
            // 语义与字面不一致，见 BizFabushiBook 字段注释；新代码用 suishiCount/songduCount。
            b.setHeartCount(suishi);
            b.setRecitationCount(songdu);
        }
    }

    /** 书目详情(fabushi:view 门): 非 approved 仅 book:manage 可看。 */
    public Map<String, Object> detailData(Long id) {
        BizFabushiBook book = requireBook(id);
        if (!LIT_APPROVED.equals(book.getStatus())
                && !com.aigicrm.security.SecurityUtils.hasAuthority("fabushi:book:manage")) {
            throw new BusinessException(404, "书目不存在");
        }
        fillDisplay(List.of(book));
        return Map.of("book", book);
    }

    /** 书目列表(fabushi:view 门): approved 全员可见; manage 门可用 status 传参查全态。 */
    public Page<BizFabushiBook> page(String categoryCode, String keyword, String status, long current, long size) {
        String st = (status == null || status.isBlank()) ? LIT_APPROVED : status;
        boolean canManage = com.aigicrm.security.SecurityUtils.hasAuthority("fabushi:book:manage");
        if (!LIT_APPROVED.equals(st) && !canManage) st = LIT_APPROVED;
        LambdaQueryWrapper<BizFabushiBook> qw = new LambdaQueryWrapper<BizFabushiBook>()
                .eq(!"all".equals(st), BizFabushiBook::getStatus, st)
                .eq(categoryCode != null && !categoryCode.isBlank(), BizFabushiBook::getCategoryCode, categoryCode)
                .like(keyword != null && !keyword.isBlank(), BizFabushiBook::getTitle, keyword)
                // 【LIST-ORDER-TIEBREAK 2026-12-08】排序键必须唯一：只按时间排，同一秒入库的书目一多翻页会漏行
                .orderByDesc(BizFabushiBook::getCreatedAt).orderByDesc(BizFabushiBook::getId);
        Page<BizFabushiBook> page = bookMapper.selectPage(new Page<>(current, size), qw);
        fillDisplay(page.getRecords());
        return page;
    }

    /** 人人提交书目(fabushi:create 门): 一律 pending 待审核。 */
    public BizFabushiBook submit(BizFabushiBook book) {
        com.aigicrm.security.SecurityUser user = com.aigicrm.security.SecurityUtils.getCurrentUser();
        if (user == null) {
            throw new BusinessException(401, "未登录");
        }
        validateCategory(book.getCategoryCode());
        if (book.getTitle() == null || book.getTitle().isBlank()) {
            throw new BusinessException(400, "书名不能为空");
        }
        book.setId(null);
        book.setStatus("pending");
        book.setCreatedBy(user.getUserId());
        book.setApprovedBy(null);
        book.setApprovedAt(null);
        book.setRejectReason(null);
        bookMapper.insert(book);
        return book;
    }

    /** 审核通过(fabushi:book:manage 门; G3 留痕: LogAspect 切面 + PERMISSION_CHANGE 时间线)。 */
    @Transactional
    public void approve(Long id) {
        BizFabushiBook book = requireBook(id);
        book.setStatus(LIT_APPROVED);
        book.setApprovedBy(com.aigicrm.security.SecurityUtils.getCurrentUserId());
        book.setApprovedAt(LocalDateTime.now());
        book.setRejectReason(null);
        bookMapper.updateById(book);
        securityAuditService.permissionChange("fabushi_book_approve", LIT_BOOK + id + ":" + book.getTitle());
    }

    /** 驳回(fabushi:book:manage 门; 驳回原因必填留痕)。 */
    @Transactional
    public void reject(Long id, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new BusinessException(400, "驳回原因不能为空");
        }
        BizFabushiBook book = requireBook(id);
        book.setStatus("rejected");
        book.setRejectReason(reason);
        book.setApprovedBy(com.aigicrm.security.SecurityUtils.getCurrentUserId());
        bookMapper.updateById(book);
        securityAuditService.permissionChange("fabushi_book_reject", LIT_BOOK + id + ":" + book.getTitle());
    }

    /** 停用(fabushi:book:manage 门; 停用不删内容, 书目从全员列表消失)。 */
    @Transactional
    public void disable(Long id) {
        BizFabushiBook book = requireBook(id);
        book.setStatus("disabled");
        bookMapper.updateById(book);
        securityAuditService.permissionChange("fabushi_book_disable", LIT_BOOK + id + ":" + book.getTitle());
    }

    /** PDF 挂载/替换(fabushi:book:manage 门; fileId 须为 scope=fabushi 的已上传 PDF 文件, ≤100MB)。 */
    @Transactional
    public void attachPdf(Long id, Long fileId) {
        BizFabushiBook book = requireBook(id);
        if (fileId == null) {
            throw new BusinessException(400, "PDF 文件 id 不能为空");
        }
        com.aigicrm.module.file.entity.BizFile f = fileMapper.selectById(fileId);
        if (f == null || (f.getDeleted() != null && f.getDeleted() == 1)) {
            throw new BusinessException(404, "文件不存在");
        }
        if (!"fabushi".equals(f.getFileScope())) {
            throw new BusinessException(400, "PDF 须上传到法布施空间(scope=fabushi)");
        }
        // 【FILE-FABU-FOLDER-001】挂书通道落夹校验: 文件必须在「书籍」系统夹(路由在 FileController
        // 上传时按通道定死; 从分享夹/平铺时代文件挂书一律 400 引导回书目挂载入口重传)。
        Long bookFolderId = fabushiFolderService.bookFolderId();
        if (!bookFolderId.equals(f.getFolderId())) {
            throw new BusinessException(400, "PDF 应从书目管理「挂 PDF」入口上传（自动归入书籍文件夹），请重新上传");
        }
        // 2026-11-17 U1/U2 缺口修复: 类型/大小校验收口在挂载点(单点治本, 不影响 feed 附件上传)
        if (!FILE_TYPE_PDF.equals(f.getFileType())) {
            throw new BusinessException(400, "仅支持 PDF 文件(当前文件类型: "
                    + (f.getFileType() == null || f.getFileType().isEmpty() ? "未知" : f.getFileType()) + ")");
        }
        if (f.getFileSize() != null && f.getFileSize() > MAX_PDF_BYTES) {
            throw new BusinessException(400, "PDF 不能超过 100MB(当前 "
                    + (f.getFileSize() / (1024 * 1024)) + "MB)");
        }
        book.setPdfFileId(fileId);
        bookMapper.updateById(book);
    }

    /** 【D19 切片 7】管理员确认书目版式标记；仅 text/scan 两值，默认 scan 保守原样。 */
    public void updateLayoutType(Long id, String layoutType) {
        BizFabushiBook book = requireBook(id);
        String type = layoutType == null ? null : layoutType.trim();
        if (!LAYOUT_TEXT.equals(type) && !LAYOUT_SCAN.equals(type)) {
            throw new BusinessException(400, "版式标记只能是 text（文本版）或 scan（影印版）");
        }
        book.setLayoutType(type);
        bookMapper.updateById(book);
    }

    /** 待审核队列(fabushi:book:manage 门)。 */
    public List<BizFabushiBook> pendingList() {
        List<BizFabushiBook> books = bookMapper.selectList(new LambdaQueryWrapper<BizFabushiBook>()
                .eq(BizFabushiBook::getStatus, "pending")
                .orderByAsc(BizFabushiBook::getCreatedAt));
        fillDisplay(books);
        return books;
    }

    // ===== Controller 层 Map 化输出(ArchUnit: controller_must_not_depend_on_entity——
    //      Controller 不直用 Entity, 实体组装/转换收在 service; records 元素运行时实体、编译期 Map) =====

    /** 书目分页 Map 化(records/total)。 */
    public Map<String, Object> pageData(String categoryCode, String keyword, String status, long current, long size) {
        Page<BizFabushiBook> p = page(categoryCode, keyword, status, current, size);
        Map<String, Object> data = new java.util.LinkedHashMap<>();
        data.put("records", p.getRecords());
        data.put("total", p.getTotal());
        return data;
    }

    /** 提交书目 Map 化(前端 body → 实体组装收在 service)。 */
    public Map<String, Object> submitData(Map<String, Object> body) {
        BizFabushiBook book = new BizFabushiBook();
        book.setCategoryCode(body.get(LIT_CATEGORY_CODE) == null ? null : String.valueOf(body.get(LIT_CATEGORY_CODE)));
        book.setTitle(body.get(LIT_TITLE) == null ? null : String.valueOf(body.get(LIT_TITLE)));
        book.setAuthor(body.get("author") == null ? null : String.valueOf(body.get("author")));
        book.setPublisher(body.get("publisher") == null ? null : String.valueOf(body.get("publisher")));
        book.setEditionType(body.get("editionType") == null ? null : String.valueOf(body.get("editionType")));
        if (body.get("pages") != null) {
            book.setPages(Integer.valueOf(String.valueOf(body.get("pages"))));
        }
        BizFabushiBook created = submit(book);
        return Map.of("id", created.getId(), LIT_STATUS, created.getStatus());
    }

    /** 待审核队列 Map 化。 */
    public Map<String, Object> pendingData() {
        return Map.of("records", pendingList());
    }

    private void validateCategory(String categoryCode) {
        if (categoryCode == null || categoryCode.isBlank()) {
            throw new BusinessException(400, "类别不能为空");
        }
        boolean valid = dictService.listDataByCode(FabushiStatsService.DICT_FABUSHI_CATEGORY).stream()
                .anyMatch(d -> categoryCode.equals(d.getDictValue()) && Integer.valueOf(1).equals(d.getStatus()));
        if (!valid) {
            throw new BusinessException(400, "类别不存在或已停用");
        }
    }

    /** 删除书目(fabushi:book:manage 门; @TableLogic 软删, 关联心得/书架/进度保留留痕, 全部查询自动过滤)。 */
    public void deleteBook(Long id) {
        BizFabushiBook book = requireBook(id);
        bookMapper.deleteById(id);
        // 统一回收站台账：软删后可从 /api/system/recycle/books 查看/恢复；台账失败不阻断主表删除。
        Map<String, Object> snapshot = new java.util.LinkedHashMap<>();
        snapshot.put(LIT_TITLE, book.getTitle());
        snapshot.put(LIT_CATEGORY_CODE, book.getCategoryCode());
        snapshot.put(LIT_STATUS, book.getStatus());
        recycleBinService.record(LIT_RECYCLE_BOOK, id, snapshot, "管理员删除书目", "admin");
        securityAuditService.permissionChange("fabushi_book_delete", LIT_BOOK + id + ":" + book.getTitle());
    }

    private BizFabushiBook requireBook(Long id) {
        BizFabushiBook book = bookMapper.selectById(id);
        if (book == null) {
            throw new BusinessException(404, "书目不存在");
        }
        return book;
    }
}
