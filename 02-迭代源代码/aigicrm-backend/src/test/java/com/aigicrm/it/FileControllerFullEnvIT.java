package com.aigicrm.it;

import com.aigicrm.module.file.controller.FileController;
import com.aigicrm.module.file.service.FileChunkUploadService;
import com.aigicrm.module.file.service.FileService;
import com.aigicrm.module.system.service.SysUserService;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 【CONTROLLER-ENTITY-CLEANUP-DELTA-20261210 · 完整环境的钉】文件控制器在真应用上端到端打一遍（2026-12-11）。
 * 底座和几类断言的说明见 {@link AbstractControllerFullEnvIT}。
 *
 * <p>二十七个接口，按「一个文件的一生」来钉。登记；
 * 上传：台账那一行、磁盘上的字节、占的配额三处对得上，操作日志多一行；空文件、不认识的范围被拒、库里不写；
 * 没有文件夹管理权限的人不能往公共根目录传，有权限的能，传上去的文件不登录也取得到、私人的取不到；
 * 列表 = 以同一个人的身份直接问服务得到的，私人空间只看得到自己的（管理员也一样），按关键词搜和带同样条件问服务一样；
 * 按编号下载：发的是磁盘上的字节、认 Range、没被分享的人 403、不存在的 404；按存储键下载：上传者取得到、别人 403；
 * 改名：去空白、扩展名换不掉、名字留空 → 400、别人 → 403；替换：空文件 → 400，旧内容归档成一个版本（列得出、下载得到、回得去）；
 * 分享：同事在「分享给我的」里看得到（带上传人姓名）、下载得到；删除：软删、进回收站台账、配额还回去、
 * 操作日志的动作取方法上的注解；批量删除逐个报结果；批量下载发一个压缩包；
 * 文件夹：建得出、套得住、改得了名、清空之后才删得掉；存储空间 = 服务给的，申请面板多一个「在途」标记；
 * 视频预览：非视频 → 415、转码失败 → 503 且不把原文件发出去、权限和下载同源；真的视频 → 一段不超过 5 秒、没有声音的 mp4，
 * 再问一次发的是缓存的那一份（2026-12-12 补的行为钉 + 当天修掉了「真的视频也回 503」；源片是仓库里一段 19 KB 的夹具视频）；
 * 分片上传拼回原来的字节；下载令牌发得出；
 * 没有权限码 → 403，不登录 → 401（匿名下载除外）；配了守卫规则 → 上传、建夹、删除、下载都被拦，一律回 403
 * （ACTION-GUARD-403-FIX-DELTA-20261212；修之前回 500、按编号下载是空的 200）——下载类的方法在守卫那里算「导出」；
 * 名字不在守卫认的前缀里的十个写接口（改名 ×2、替换、回滚、分享、批量删除、批量下载、分片上传 ×3）靠方法上的
 * {@code @ActionGuard} 标了动作，一样被拦（ACTION-GUARD-COVERAGE-DELTA-20261212；之前规则管不着）；
 * 配了「隐藏类型」字段规则的人 → 列表里没有这个字段；
 * 公共文件的下载和列表同口径（FILE-DOWNLOAD-SCOPE-ALIGN-DELTA-20261218；修之前公共列表里看不到的文件按编号照样下得到）：
 * 列表里看不到 → 403，看得到 → 下得到，列表和下载对同一个人的结论一致，没放进夹的和放进公共夹的都一样；
 * 不登录的公开地址没动；
 * 批量下载和单个下载是同一处判定：单个下载回「仅预览」的不进包，分享给我的进包（修之前两样都是反的）。</p>
 *
 * <p>夹具：文件都是经接口上传的（收尾时删台账行；字节落在这个测试进程自己的上传目录里，跟着目录一起清）。
 * 传文件的都是夹具账号（多数只看自己；公共文件那几条用例另配了看全公司的、看本办事处的），碰不到库里别人的数据。</p>
 */
class FileControllerFullEnvIT extends AbstractControllerFullEnvIT {

    private static final String BASE = "/api/file";
    private static final String LIST = BASE + "/list";
    private static final String VIEW = "file:view";
    private static final String UPLOAD = "file:upload";
    private static final String DOWNLOAD = "file:download";
    private static final String EDIT = "file:edit";
    private static final String REMOVE = "file:delete";
    private static final String SHARE = "file:share";
    private static final String FOLDER_CREATE = "file:folder:create";
    private static final String FOLDER_RENAME = "file:folder:rename";
    private static final String FOLDER_DELETE = "file:folder:delete";
    private static final String FOLDER_MANAGE = "file:folder:manage";
    private static final String TABLE = "biz_file";
    private static final String FOLDERS = "biz_file_folder";
    /** 动作守卫认的实体名：控制器类名去掉 Controller、首字母小写 */
    private static final String GUARD_ENTITY = "file";
    /** 被隐藏的字段 */
    private static final String HIDDEN = "fileType";
    /** 库里不会有的一个编号 */
    private static final long UNKNOWN = 999_999_999L;

    private long owner;
    private long mate;
    private long outsider;
    private long admin;
    private long denied;
    private long ruleBound;
    /** 【FILE-DOWNLOAD-SCOPE-ALIGN-DELTA-20261218】公共文件的下载按查看范围判：三个范围各不相同的人，和一个办事处 */
    private long narrow;
    private long wide;
    private long office;
    private long officeBoss;
    private long officePeer;
    /** 【FILE-DOWNLOAD-SCOPE-ALIGN-DELTA-20261218 · 第五张】上传人办事处 ≠ 部门：钉「没夹的公共文件下载跟列表同一个锚（上传人）」 */
    private long crossOffice;
    private long crossDept;
    private long crossUploader;
    private long crossOfficeMate;
    private long crossOfficeViewer;
    /** 经接口建出来的文件、文件夹（收尾时先清挂在它们身上的版本、分享、台账） */
    private final List<Long> madeFiles = new ArrayList<>();

    @BeforeAll
    void seed() {
        owner = userWith("文件-本人", VIEW, UPLOAD, DOWNLOAD, EDIT, REMOVE, SHARE, FOLDER_CREATE, FOLDER_RENAME, FOLDER_DELETE);
        mate = userWith("文件-同事", VIEW, DOWNLOAD);
        outsider = userWith("文件-无权限");
        admin = adminIn(company, "文件-管理员", VIEW, UPLOAD, DOWNLOAD, EDIT, REMOVE, SHARE, FOLDER_CREATE, FOLDER_RENAME,
                FOLDER_DELETE, FOLDER_MANAGE);
        // 权限码给全：这个账号被拦只该是因为守卫，不该混进「没有权限码」的 403
        denied = userWith("文件-守卫", VIEW, UPLOAD, DOWNLOAD, EDIT, REMOVE, SHARE, FOLDER_CREATE, FOLDER_RENAME, FOLDER_DELETE);
        // 上传、建夹、删除按方法名前缀就能认出来；下载类的三个方法（按编号、按存储键、按版本）按前缀算「导出」；
        // 改名、替换、回滚、分享这些靠方法上的 @ActionGuard（ACTION-GUARD-COVERAGE-DELTA-20261212）
        denyActions(denied, "文件-守卫", GUARD_ENTITY, "upload", "create", "delete", "export", "edit");
        ruleBound = userWith("文件-隐藏类型", VIEW, UPLOAD);
        bindRule(ruleBound, "文件-隐藏类型", "field_visible", "customer", "{\"hidden\":[\"" + HIDDEN + "\"]}");
        // 【FILE-DOWNLOAD-SCOPE-ALIGN-DELTA-20261218】三个都只带查看、下载两个码，档案里配的查看范围各不相同。
        // 范围行要在这个人第一次调接口之前配（类注释）
        narrow = userWith("文件-只看自己", VIEW, DOWNLOAD);
        fx.userScope(narrow, "file", "view", "self", "OWNER");
        wide = userWith("文件-看全公司", VIEW, DOWNLOAD);
        fx.userScope(wide, "file", "view", "all", "OWNER");
        office = fx.dept("文件-办事处", company, 3);
        officeBoss = userIn(office, "文件-办事处主管", VIEW, UPLOAD, DOWNLOAD, FOLDER_MANAGE);
        officePeer = userIn(office, "文件-办事处同事", VIEW, DOWNLOAD);
        fx.userScope(officePeer, "file", "view", "dept", "ORG");
        // 【第五张】部门挂公司下面（不在这个办事处之下），办事处字段是另一个节点——file.org_id 会记成办事处
        crossOffice = fx.dept("文件-跨办事处", company, 3);
        crossDept = fx.dept("文件-跨部门", company, 4);
        crossUploader = userInDeptWithOffice(crossDept, crossOffice, "文件-跨上传人", VIEW, UPLOAD, DOWNLOAD, FOLDER_MANAGE);
        crossOfficeMate = userInDeptWithOffice(crossOffice, crossOffice, "文件-跨办事处同事", VIEW, UPLOAD, DOWNLOAD, FOLDER_MANAGE);
        crossOfficeViewer = userInDeptWithOffice(crossOffice, crossOffice, "文件-跨办事处查看者", VIEW, DOWNLOAD);
        fx.userScope(crossOfficeViewer, "file", "view", "office", "ORG");
    }

    /** 【第五张】一个在用账号，部门和办事处分两个节点给；角色范围默认只看自己 */
    private long userInDeptWithOffice(long deptId, long officeId, String name, String... permissions) {
        long userId = fx.user(name, deptId, officeId, null);
        ItFixtures.Role role = fx.role(name, "self");
        for (String permission : permissions) {
            fx.grantPermission(role, permission);
        }
        fx.grantRole(userId, role);
        return userId;
    }

    /** 版本、分享、回收站台账、上传会话是接口替夹具建出来的：哪条用例半路断了，也别把它们留在库里（先于基类收尾执行） */
    @AfterAll
    void cleanWhatHangsOnTheMadeOnes() {
        for (long file : madeFiles) {
            for (long row : appJdbc.queryForList("SELECT id FROM biz_file_version WHERE file_id = ?", Long.class, file)) {
                fx.cleanupLater("biz_file_version", row);
            }
            for (long row : appJdbc.queryForList("SELECT id FROM biz_file_share WHERE file_id = ?", Long.class, file)) {
                fx.cleanupLater("biz_file_share", row);
            }
        }
        for (long user : List.of(owner, admin, denied, ruleBound)) {
            for (long row : appJdbc.queryForList("SELECT id FROM biz_recycle_bin WHERE deleted_by = ?", Long.class, user)) {
                fx.cleanupLater("biz_recycle_bin", row);
            }
            for (long row : appJdbc.queryForList("SELECT id FROM biz_upload_session WHERE uploader_id = ?", Long.class, user)) {
                fx.cleanupLater("biz_upload_session", row);
            }
        }
    }

    // ==================== 登记 ====================

    @Test
    void registeredEndpoints_areExactlyTheRecordedOnes() {
        assertEndpoints(FileController.class,
                "DELETE /api/file/{id}=deleteFile",
                "DELETE /api/file/folders/{id}=deleteFolder",
                "GET /api/file/{id}/preview=preview",
                "GET /api/file/{id}/versions=listVersions",
                "GET /api/file/{id}/versions/{versionNo}/download=downloadVersion",
                "GET /api/file/download-token=downloadToken",
                "GET /api/file/download/**=download",
                "GET /api/file/download/{id}=downloadById",
                "GET /api/file/download/public/**=downloadPublic",
                "GET /api/file/folders=getFolderTree",
                "GET /api/file/list=pageFiles",
                "GET /api/file/shared-to-me=sharedToMe",
                "GET /api/file/shared-to-me/count=sharedToMeCount",
                "GET /api/file/storage=getStorageInfo",
                "GET /api/file/storage/apply-info=storageApplyInfo",
                "POST /api/file/batch-download=batchDownload",
                "POST /api/file/batch-delete=batchDelete",
                "POST /api/file/chunk/init=chunkInit",
                "POST /api/file/chunk/{uploadId}=chunkPut",
                "POST /api/file/chunk/{uploadId}/complete=chunkComplete",
                "POST /api/file/folders=createFolder",
                "POST /api/file/upload=upload",
                "POST /api/file/{id}/replace=replaceFile",
                "POST /api/file/{id}/share=shareFile",
                "POST /api/file/{id}/versions/{versionNo}/rollback=rollbackToVersion",
                "PUT /api/file/{id}/rename=renameFile",
                "PUT /api/file/folders/{id}=renameFolder");
    }

    // ==================== 上传 ====================

    @Test
    void upload_landsTheRowAndTheBytes_takesStorage_andIsLogged() throws Exception {
        long usedBefore = storageUsedOf(owner);
        long logs = logCount(owner);

        JsonNode file = uploadBytes(owner, "合同.txt", "第一版内容".getBytes(StandardCharsets.UTF_8), "private", null);

        long id = file.path("id").asLong();
        String key = file.path("ossKey").asString();
        assertEquals("合同.txt", file.path("fileName").asString(), "文件名");
        assertEquals("第一版内容".getBytes(StandardCharsets.UTF_8).length, file.path("fileSize").asLong(), "大小");
        assertEquals("TXT", file.path("fileType").asString(), "类型按扩展名");
        assertEquals("private", file.path("fileScope").asString(), "范围");
        assertEquals(owner, file.path("uploaderId").asLong(), "上传人");
        assertTrue(key.startsWith("private/"), "私人文件落在 private 下");
        Map<String, Object> row = appJdbc.queryForMap("SELECT file_name, file_size, file_type, file_scope, uploader_id, oss_key "
                + "FROM " + TABLE + " WHERE id = ?", id);
        assertEquals("合同.txt", row.get("file_name"), "台账上的文件名");
        assertEquals("TXT", row.get("file_type"), "台账上的类型");
        assertEquals(owner, ((Number) row.get("uploader_id")).longValue(), "台账上的上传人");
        assertEquals(key, row.get("oss_key"), "台账上的存储键");
        Path stored = ENV.uploadDir().resolve(key);
        assertTrue(Files.isRegularFile(stored), "磁盘上有这个文件");
        assertEquals("第一版内容", Files.readString(stored, StandardCharsets.UTF_8), "内容一字不差");
        assertEquals(usedBefore + file.path("fileSize").asLong(), storageUsedOf(owner), "占上传人的配额");
        assertEquals(logs + 1, logCount(owner), "上传进操作日志");
        assertLatestLog(owner, "文件", "上传", "合同.txt", "上传");
    }

    @Test
    void upload_refusesAnEmptyFileAndAnUnknownScope_andThePublicRootNeedsTheFolderManageCode() throws Exception {
        long before = count("SELECT COUNT(*) FROM " + TABLE + " WHERE uploader_id IN (?, ?)", owner, admin);

        assertBusinessError(call(owner, uploadRequest("空的.txt", new byte[0], "private", null)),
                400, 400, null, "请选择要上传的文件", "空文件");
        assertBusinessError(call(owner, uploadRequest("范围.txt", "内容".getBytes(StandardCharsets.UTF_8), "shared", null)),
                403, 403, null, "非法的文件范围", "不认识的范围");
        assertBusinessError(call(owner, uploadRequest("公共的.txt", "内容".getBytes(StandardCharsets.UTF_8), "public", null)),
                403, 403, null, "公共根目录上传需要 file:folder:manage 权限", "没有文件夹管理权限的人往公共根目录传");
        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE + " WHERE uploader_id IN (?, ?)", owner, admin), "三次都被拒了，库里不写");

        JsonNode made = uploadBytes(admin, "公共的.txt", "给大家的".getBytes(StandardCharsets.UTF_8), "public", null);

        assertEquals("public", made.path("fileScope").asString(), "有权限的人可以往公共根目录传");
        assertTrue(made.path("ossKey").asString().startsWith("public/"), "公共文件落在 public 下");
    }

    // ==================== 读 ====================

    @Test
    void theList_equalsWhatTheServiceGivesTheSameUser_andPrivateMeansOnlyYourOwn() throws Exception {
        long mine = upload(owner, "列表里的.txt", "甲", "private", null);
        long theirs = upload(admin, "别人的.txt", "乙", "private", null);

        Reply reply = call(owner, get(LIST).param("scope", "private"));

        assertDataEqualsService(owner, reply, () -> service().pageFiles(1, 10, null, "private", null, owner), "本人调私人文件列表");
        List<Long> shown = ids(records(assertOk(reply, "私人文件列表")));
        assertTrue(shown.contains(mine), "自己的在");
        assertFalse(shown.contains(theirs), "别人的私人文件不在（私人空间只看得到自己的）");
        assertFalse(ids(records(assertOk(call(admin, get(LIST).param("scope", "private")), "管理员调私人文件列表"))).contains(mine),
                "管理员也看不到别人的私人文件");
    }

    @Test
    void theList_withAKeyword_equalsWhatTheServiceGivesWithTheSameOne() throws Exception {
        long apple = upload(owner, "苹果.txt", "甲", "private", null);
        long banana = upload(owner, "香蕉.txt", "乙", "private", null);

        Reply reply = call(owner, get(LIST).param("scope", "private").param("keyword", "苹果"));

        assertDataEqualsService(owner, reply, () -> service().pageFiles(1, 10, null, "private", "苹果", owner), "按关键词搜");
        List<Long> shown = ids(records(assertOk(reply, "按关键词搜")));
        assertTrue(shown.contains(apple), "搜得到");
        assertFalse(shown.contains(banana), "别的不在");
    }

    @Test
    void aUserWithAHiddenFieldRule_getsTheListWithoutThatField() throws Exception {
        upload(ruleBound, "隐藏类型的.txt", "甲", "private", null);

        assertFilteredLikeService(ruleBound, call(ruleBound, get(LIST).param("scope", "private")), HIDDEN,
                () -> service().pageFiles(1, 10, null, "private", null, ruleBound), "配了隐藏「类型」的人调文件列表");
    }

    // ==================== 下载 ====================

    @Test
    void downloadById_servesTheBytes_honoursARange_andOnlyToThoseWhoMay() throws Exception {
        String text = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ";
        long mine = upload(owner, "下载.txt", text, "private", null);

        MvcResult whole = perform(owner, get(BASE + "/download/" + mine));

        assertEquals(200, whole.getResponse().getStatus(), "上传者下载得到");
        assertEquals(text, whole.getResponse().getContentAsString(StandardCharsets.UTF_8), "发的是磁盘上的字节");
        assertTrue(String.valueOf(whole.getResponse().getHeader("Content-Disposition")).startsWith("attachment; "),
                "文本文件只能下载");
        MvcResult ranged = perform(owner, get(BASE + "/download/" + mine).header("Range", "bytes=4-7"));
        assertEquals(206, ranged.getResponse().getStatus(), "带 Range 回 206");
        assertEquals("4567", ranged.getResponse().getContentAsString(StandardCharsets.UTF_8), "认 Range");
        MvcResult refused = perform(mate, get(BASE + "/download/" + mine));
        assertEquals(403, refused.getResponse().getStatus(), "没被分享的人");
        assertEquals(0, refused.getResponse().getContentLength(), "不发任何字节");
        assertEquals(404, perform(owner, get(BASE + "/download/" + UNKNOWN)).getResponse().getStatus(), "不存在的文件");
    }

    @Test
    void keyedDownload_isForTheUploader_andThePublicOneNeedsNoLogin() throws Exception {
        long mine = upload(owner, "按键取的.txt", "私人的", "private", null);
        long open = upload(admin, "公开的.txt", "大家的", "public", null);
        String ownKey = ossKeyOf(mine);
        String openKey = ossKeyOf(open);

        MvcResult asOwner = perform(owner, get(BASE + "/download/" + ownKey));
        assertEquals(200, asOwner.getResponse().getStatus(), "上传者按存储键取得到");
        assertEquals("私人的", asOwner.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertEquals(403, perform(mate, get(BASE + "/download/" + ownKey)).getResponse().getStatus(), "别人取不到");
        assertEquals(404, perform(owner, get(BASE + "/download/private/no-such-file.txt")).getResponse().getStatus(), "没有这个存储键");

        MvcResult anonymous = performAnonymously(get(BASE + "/download/" + openKey));
        assertEquals(200, anonymous.getResponse().getStatus(), "公开文件不登录也取得到");
        assertEquals("大家的", anonymous.getResponse().getContentAsString(StandardCharsets.UTF_8));
        assertTrue(String.valueOf(anonymous.getResponse().getHeader("Content-Disposition")).startsWith("attachment; "),
                "文本文件只能下载");
        assertEquals(404, callWithoutLogin(get(BASE + "/download/public/no-such-file.txt")).status(), "没有这个公开文件");
        // 越出根目录、落到 public 之外这两种地址，在最小调用环境那层钉（FileDownloadShapeTest）：这里的请求构造器会先把 ../ 规整掉
        assertEquals(401, callWithoutLogin(get(BASE + "/download/" + ownKey)).status(), "不登录按存储键取私人的文件");
    }

    // ==================== 【FILE-DOWNLOAD-SCOPE-ALIGN-DELTA-20261218】公共文件的下载和列表同口径 ====================
    // 修之前：只要是公共文件，下载判定头一行就放过去了——公共列表里看不到的文件，按编号照样下得到。
    // 修之后：不是自己传的、也没分享给我的公共文件，按这个人的查看范围判，列表里看得见才下得到。
    // 不登录的公开地址（/download/public/…）是另一条通道，这次没动。

    @Test
    void aPublicFile_isNotDownloadableByThoseWhoseListDoesNotShowIt() throws Exception {
        long open = upload(admin, "公共的.txt", "大家的", "public", null);

        MvcResult refused = perform(mate, get(BASE + "/download/" + open));
        assertEquals(403, refused.getResponse().getStatus(), "只看自己的人：按编号下不到");
        assertEquals(0, refused.getResponse().getContentLength(), "不发任何字节");
        assertFalse(ids(records(assertOk(call(mate, get(LIST).param("scope", "public")), "他的公共列表"))).contains(open),
                "他的公共列表里确实没有这个文件");
        assertEquals("大家的", downloaded(admin, BASE + "/download/" + open), "传的人照旧下得到");
        assertEquals(200, performAnonymously(get(BASE + "/download/" + ossKeyOf(open))).getResponse().getStatus(),
                "不登录的公开地址照旧");
    }

    @Test
    void aPublicFile_followsTheViewScopeOfThePersonAsking_exactlyAsTheListDoes() throws Exception {
        long companyWide = upload(admin, "公共的.txt", "大家的", "public", null);
        long fromTheOffice = upload(officeBoss, "办事处的.txt", "办事处的", "public", null);

        assertEquals(403, perform(narrow, get(BASE + "/download/" + companyWide)).getResponse().getStatus(),
                "只看自己的人：下不到");
        assertEquals("大家的", downloaded(wide, BASE + "/download/" + companyWide), "看全公司的人：下得到");

        List<Long> officeList = ids(records(assertOk(call(officePeer, get(LIST).param("scope", "public")), "本办事处的人的公共列表")));
        assertTrue(officeList.contains(fromTheOffice), "本办事处的人：列表里有本办事处传的");
        assertFalse(officeList.contains(companyWide), "本办事处的人：列表里没有公司本部传的");
        assertEquals("办事处的", downloaded(officePeer, BASE + "/download/" + fromTheOffice), "列表里有 → 下得到");
        assertEquals(403, perform(officePeer, get(BASE + "/download/" + companyWide)).getResponse().getStatus(),
                "列表里没有 → 下不到");
    }

    @Test
    void aFileInAPublicFolder_isNotDownloadableByThoseWhoseListDoesNotShowIt_andNotInTheirPackage() throws Exception {
        long folder = createFolder(admin, "公共的夹", "public", 0L);
        long inside = upload(admin, "公共夹里的.txt", "给大家的", "public", folder);

        assertEquals(403, perform(mate, get(BASE + "/download/" + inside)).getResponse().getStatus(),
                "只看自己的人：按编号下不到");
        assertFalse(ids(records(assertOk(call(mate, get(LIST).param("scope", "public").param("folderId", String.valueOf(folder))),
                "他的这个夹的列表"))).contains(inside), "夹的列表里也没有它");
        assertBusinessError(call(mate, json(post(BASE + "/batch-download"), Map.of("ids", List.of(inside)))),
                400, 400, null, "无可下载文件", "批量下载：也不在包里");
        assertEquals(403, perform(officePeer, get(BASE + "/download/" + inside)).getResponse().getStatus(),
                "看本办事处的人：公司本部建的夹里的文件下不到");
        assertEquals("给大家的", downloaded(admin, BASE + "/download/" + inside), "管理员照旧下得到");
    }

    // ==================== 【FILE-DOWNLOAD-SCOPE-ALIGN-DELTA-20261218 · 第五张】没夹的公共文件下载跟列表同一个锚（上传人） ====================
    // 修之前：没夹的公共文件下载按 file.org_id（上传人办事处 ?? 部门）判 ORG 档，列表按上传人判 OWNER 档——
    // 上传人办事处 ≠ 部门时两边分叉（列表里有、下载 403 或反过来）。修之后夹内的仍看夹的归属组织，没夹的按上传人。

    @Test
    void aFolderlessPublicFile_followsTheUploaderAnchor_exactlyAsTheListDoes() throws Exception {
        // 上传人的部门（crossDept）不在自己的办事处（crossOffice）之下 → 本办事处的人按上传人锚看不到他传的文件；
        // 但他传的公共文件 file.org_id 记的是办事处（crossOffice），修之前按 org 判就会放行
        long fromCross = upload(crossUploader, "跨办事处上传的.txt", "办事处≠部门", "public", null);
        assertEquals(crossOffice, appJdbc.queryForObject("SELECT org_id FROM " + TABLE + " WHERE id = ?", Long.class, fromCross),
                "file.org_id 记的是上传人的办事处");

        assertFalse(ids(records(assertOk(call(crossOfficeViewer, get(LIST).param("scope", "public")), "他的公共列表"))).contains(fromCross),
                "本办事处的人的列表里没有它");
        assertEquals(403, perform(crossOfficeViewer, get(BASE + "/download/" + fromCross)).getResponse().getStatus(),
                "列表里没有 → 也下不到（修之前按 file.org_id 判会放行）");

        // 对照：部门就在本办事处之下的上传人传的 → 列表里有，也下得到
        long fromMate = upload(crossOfficeMate, "同办事处上传的.txt", "同办事处", "public", null);
        assertTrue(ids(records(assertOk(call(crossOfficeViewer, get(LIST).param("scope", "public")), "他的公共列表"))).contains(fromMate),
                "本办事处的人传的：列表里有");
        assertEquals("同办事处", downloaded(crossOfficeViewer, BASE + "/download/" + fromMate), "列表里有 → 下得到");
    }

    // ==================== 改名、替换、版本 ====================

    @Test
    void rename_trimsTheName_keepsTheOriginalExtension_andRefusesABlankNameAndOthers() throws Exception {
        long mine = upload(owner, "原 名.txt", "内容", "private", null);

        assertOk(call(owner, rename(mine, "  改过的名字  ")), "改名");
        assertEquals("改过的名字.txt", fileNameOf(mine), "去空白，扩展名还是原来的");
        assertOk(call(owner, rename(mine, "想换格式.png")), "想连扩展名一起换");
        assertEquals("想换格式.txt", fileNameOf(mine), "扩展名换不掉");
        assertBusinessError(call(owner, rename(mine, "  ")), 400, 400, null, "文件名不能为空", "名字留空");
        assertBusinessError(call(owner, rename(UNKNOWN, "x")), 400, 400, null, "文件不存在", "改一个不存在的文件");
        assertDeniedByPermission(call(mate, rename(mine, "x")), "没有权限码的人改名");
        assertEquals("想换格式.txt", fileNameOf(mine), "被拒的几次都没动名字");
    }

    @Test
    void replace_archivesTheOldContent_asAVersionThatCanBeListedDownloadedAndRolledBackTo() throws Exception {
        long mine = upload(owner, "版本.txt", "第一版", "private", null);

        assertBusinessError(call(owner, multipart(BASE + "/" + mine + "/replace").file(part("空的.txt", ""))),
                400, 400, null, "请选择要替换的文件", "空文件替换");

        JsonNode replaced = assertOk(call(owner, multipart(BASE + "/" + mine + "/replace").file(part("版本.txt", "第二版的内容"))),
                "替换").path("data");
        assertEquals(2, replaced.path("version").asInt(), "版本号加一");
        assertEquals("第二版的内容".getBytes(StandardCharsets.UTF_8).length, replaced.path("fileSize").asLong(), "大小换成新的");
        assertEquals("第二版的内容", downloaded(owner, BASE + "/download/" + mine), "现在下载到的是新内容");

        Reply versions = call(owner, get(BASE + "/" + mine + "/versions"));
        assertDataEqualsService(owner, versions, () -> service().listVersions(mine), "读版本列表");
        JsonNode archived = assertOk(versions, "版本列表").path("data").get(0);
        assertEquals(1, archived.path("versionNo").asInt(), "旧的那一版");
        assertEquals("版本.txt", archived.path("fileName").asString(), "旧版本记着当时的文件名");
        assertFalse(archived.has("ossKey"), "版本列表不带存储键");

        assertEquals("第一版", downloaded(owner, BASE + "/" + mine + "/versions/1/download"), "旧版本的内容下载得到");

        JsonNode rolled = assertOk(call(owner, post(BASE + "/" + mine + "/versions/1/rollback")), "回滚").path("data");
        assertEquals(3, rolled.path("version").asInt(), "回滚也是新的一版");
        assertEquals("第一版", downloaded(owner, BASE + "/download/" + mine), "内容回到第一版");
    }

    // ==================== 分享、删除、批量 ====================

    @Test
    void share_letsTheMateSeeItAndDownloadIt_andIsLogged() throws Exception {
        long mine = upload(owner, "分享.txt", "给你看", "private", null);

        assertDeniedByPermission(call(mate, json(post(BASE + "/" + mine + "/share"), Map.of("userIds", List.of(owner)))),
                "没有分享权限码的人分享");
        long logs = logCount(owner);

        assertOk(call(owner, json(post(BASE + "/" + mine + "/share"), Map.of("userIds", List.of(mate)))), "分享给同事");

        assertEquals(logs + 1, logCount(owner), "分享进操作日志");
        assertLatestLog(owner, "文件", "分享", "ID:" + mine, "分享");
        Reply sharedToMate = call(mate, get(BASE + "/shared-to-me"));
        assertDataEqualsService(mate, sharedToMate, () -> service().pageSharedToMe(1, 10, null), "同事读「分享给我的」");
        JsonNode mineRow = rowWhere(records(assertOk(sharedToMate, "分享给我的")), "id", mine);
        assertEquals(realNameOf(owner), mineRow.path("uploaderName").asString(), "带着上传人姓名");
        assertDataEqualsService(mate, call(mate, get(BASE + "/shared-to-me/count")), () -> service().countSharedToMe(),
                "同事读「分享给我的」数量");
        assertEquals("给你看", downloaded(mate, BASE + "/download/" + mine), "同事现在下载得到");
    }

    @Test
    void delete_softDeletesTheFile_recordsItInTheRecycleBin_givesTheStorageBack_andIsLogged() throws Exception {
        long mine = upload(owner, "要删的.txt", "再见", "private", null);
        long usedBefore = storageUsedOf(owner);

        assertDeniedByPermission(call(mate, delete(BASE + "/" + mine)), "没有删除权限码的人");
        long logs = logCount(owner);

        assertOk(call(owner, delete(BASE + "/" + mine)), "删自己的文件");

        Map<String, Object> row = appJdbc.queryForMap("SELECT deleted, deleted_by, file_size FROM " + TABLE + " WHERE id = ?", mine);
        assertEquals(1, ((Number) row.get("deleted")).intValue(), "删除是软删");
        assertEquals(owner, ((Number) row.get("deleted_by")).longValue(), "记下是谁删的");
        assertEquals(usedBefore - ((Number) row.get("file_size")).longValue(), storageUsedOf(owner), "配额还回去");
        assertEquals(logs + 1, logCount(owner), "删除进操作日志");
        assertLatestLog(owner, "文件", "删除文件", "ID:" + mine, "删除文件（动作取方法上的注解）");
        assertEquals(404, perform(owner, get(BASE + "/download/" + mine)).getResponse().getStatus(), "删掉的下载不到");
        assertBusinessError(call(owner, get(BASE + "/" + mine + "/versions")), 400, 400, null, "文件不存在", "删掉的读不了版本");
        assertFalse(ids(records(assertOk(call(owner, get(LIST).param("scope", "private")), "删掉之后的列表"))).contains(mine),
                "列表里也没有了");
        assertEquals(1L, count("SELECT COUNT(*) FROM biz_recycle_bin WHERE biz_type = 'file' AND biz_id = ?", mine), "回收站台账里有一行");
        assertOk(call(owner, delete(BASE + "/" + UNKNOWN)), "删一个不存在的：照样成功、什么都不做（既有行为）");
    }

    @Test
    void batchDelete_reportsWhatHappenedToEachFile() throws Exception {
        long mine = upload(owner, "批量删的.txt", "甲", "private", null);
        long theirs = upload(admin, "批量删不到的.txt", "乙", "private", null);

        JsonNode outcome = assertOk(call(owner, json(post(BASE + "/batch-delete"), Map.of("ids", List.of(mine, theirs)))),
                "批量删除").path("data");

        assertEquals("OK", outcome.path(String.valueOf(mine)).asString(), "自己的删掉了");
        assertNotEquals("OK", outcome.path(String.valueOf(theirs)).asString(), "别人的私人文件删不掉，写明原因");
        assertEquals(0L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ? AND deleted = 0", mine), "自己的没了");
        assertEquals(1L, count("SELECT COUNT(*) FROM " + TABLE + " WHERE id = ? AND deleted = 0", theirs), "别人的还在");
        assertOk(call(owner, json(post(BASE + "/batch-delete"), Map.of())), "不带编号");
    }

    @Test
    void batchDownload_streamsOneZipWithEveryFileInIt() throws Exception {
        long first = upload(owner, "打包甲.txt", "甲", "private", null);
        long second = upload(owner, "打包乙.txt", "乙", "private", null);

        MvcResult result = perform(owner, json(post(BASE + "/batch-download"), Map.of("ids", List.of(first, second))));

        assertEquals(200, result.getResponse().getStatus(), "发一个压缩包");
        assertEquals(2, zipEntries(result.getResponse().getContentAsByteArray()), "里面两个文件");
    }

    // ==================== 【FILE-DOWNLOAD-SCOPE-ALIGN-DELTA-20261218】批量下载和单个下载同一处判定 ====================

    @Test
    void batchDownload_leavesOutAPreviewOnlyFile_thatTheSingleDownloadRefuses() throws Exception {
        long folder = createFolder(owner, "仅预览的夹", 0L);
        long previewOnly = upload(owner, "只能预览的.txt", "看就好", "private", folder);
        long plain = upload(owner, "打包的.txt", "可以下", "private", null);
        appJdbc.update("UPDATE " + FOLDERS + " SET downloadable = 0 WHERE id = ?", folder);

        assertEquals(403, perform(owner, get(BASE + "/download/" + previewOnly)).getResponse().getStatus(),
                "单个下载：夹是「仅预览」，回 403");
        MvcResult mixed = perform(owner, json(post(BASE + "/batch-download"), Map.of("ids", List.of(previewOnly, plain))));
        assertEquals(200, mixed.getResponse().getStatus(), "有一个能下的就发包");
        assertEquals(1, zipEntries(mixed.getResponse().getContentAsByteArray()), "仅预览的那个不在包里");
        assertBusinessError(call(owner, json(post(BASE + "/batch-download"), Map.of("ids", List.of(previewOnly)))),
                400, 400, null, "无可下载文件", "全是仅预览的：不发包");
    }

    @Test
    void batchDownload_includesAFileSharedToMe_thatTheSingleDownloadAllows() throws Exception {
        long mine = upload(owner, "分享打包.txt", "给你", "private", null);
        assertOk(call(owner, json(post(BASE + "/" + mine + "/share"), Map.of("userIds", List.of(mate)))), "分享给同事");

        assertEquals("给你", downloaded(mate, BASE + "/download/" + mine), "单个下载：分享给我的下得到");
        MvcResult packed = perform(mate, json(post(BASE + "/batch-download"), Map.of("ids", List.of(mine))));
        assertEquals(200, packed.getResponse().getStatus(), "批量下载：也在包里");
        assertEquals(1, zipEntries(packed.getResponse().getContentAsByteArray()), "包里有它");
    }

    // ==================== 【FILE-DOWNLOAD-SCOPE-ALIGN-DELTA-20261218 · 第四张】旧版本内容下载和现行版本同一处判定 ====================

    @Test
    void versionDownload_honorsPreviewOnlySwitch_andShareeAccess_theSameWayAsTheCurrentVersion() throws Exception {
        // ① 仅预览的夹：现行版本下不了，旧版本也下不了（修之前旧版本只问 checkFile，上传者照样下得到）
        long previewFolder = createFolder(owner, "版本仅预览的夹", 0L);
        long inFolder = upload(owner, "有版本的.txt", "第一版", "private", previewFolder);
        assertOk(call(owner, multipart(BASE + "/" + inFolder + "/replace").file(part("有版本的.txt", "第二版"))), "替换出旧版本");
        appJdbc.update("UPDATE " + FOLDERS + " SET downloadable = 0 WHERE id = ?", previewFolder);

        assertEquals(403, perform(owner, get(BASE + "/download/" + inFolder)).getResponse().getStatus(),
                "仅预览的夹：现行版本 403");
        assertEquals(403, perform(owner, get(BASE + "/" + inFolder + "/versions/1/download")).getResponse().getStatus(),
                "仅预览的夹：旧版本同样 403（和现行版本同一处判定）");

        appJdbc.update("UPDATE " + FOLDERS + " SET downloadable = 1 WHERE id = ?", previewFolder);
        assertEquals("第一版", downloaded(owner, BASE + "/" + inFolder + "/versions/1/download"), "夹允许下载后旧版本下得到");

        // ② 分享给同事：没有夹的私人文件，现行版本和旧版本都下得到（修之前旧版本被 checkFile 挡回 403）
        long shared = upload(owner, "分享旧版本.txt", "第一版", "private", null);
        assertOk(call(owner, multipart(BASE + "/" + shared + "/replace").file(part("分享旧版本.txt", "第二版"))), "替换出旧版本");
        assertOk(call(owner, json(post(BASE + "/" + shared + "/share"), Map.of("userIds", List.of(mate)))), "分享给同事");

        assertEquals("第二版", downloaded(mate, BASE + "/download/" + shared), "被分享者：现行版本下得到");
        assertEquals("第一版", downloaded(mate, BASE + "/" + shared + "/versions/1/download"), "被分享者：旧版本也下得到");
        assertEquals(403, perform(narrow, get(BASE + "/" + shared + "/versions/1/download")).getResponse().getStatus(),
                "不在范围、没被分享的人：旧版本 403");
    }

    // ==================== 文件夹 ====================

    @Test
    void folders_canBeCreatedNestedRenamedAndDeletedOnceTheyAreEmpty() throws Exception {
        assertBusinessError(call(owner, folderRequest("怪类型", "shared", 0L)),
                400, 400, null, "不支持的文件夹类型", "类型不在白名单里");

        long parent = createFolder(owner, "外层", 0L);
        long child = createFolder(owner, "内层", parent);

        Reply tree = call(owner, get(BASE + "/folders").param("scope", "private"));
        assertDataEqualsService(owner, tree, () -> service().getFolderTree("private", owner), "本人读私人文件夹树");
        assertEquals(List.of(child), ids(nodeOf(assertOk(tree, "文件夹树").path("data"), parent).path("children")), "子文件夹挂在外层下面");

        long inside = upload(owner, "夹里的.txt", "丙", "private", parent);
        Reply inFolder = call(owner, get(LIST).param("scope", "private").param("folderId", String.valueOf(parent)));
        assertDataEqualsService(owner, inFolder, () -> service().pageFiles(1, 10, parent, "private", null, owner), "按文件夹列文件");
        assertTrue(ids(records(assertOk(inFolder, "夹里的文件"))).contains(inside), "传进夹的文件在夹里");

        assertOk(call(owner, json(put(BASE + "/folders/" + parent), Map.of("folderName", "  改过的夹  "))), "文件夹改名");
        assertEquals("改过的夹", folderNameOf(parent), "去空白");
        assertBusinessError(call(owner, json(put(BASE + "/folders/" + parent), Map.of("folderName", "  "))),
                400, 400, null, "文件夹名称不能为空", "名字留空");
        assertBusinessError(call(owner, json(put(BASE + "/folders/" + UNKNOWN), Map.of("folderName", "x"))),
                400, 400, null, "文件夹不存在", "改一个不存在的文件夹");
        assertBusinessError(call(owner, delete(BASE + "/folders/" + parent)), 400, 400, null, "文件夹内还有文件，请先清空后再删除",
                "夹里还有文件");
        assertOk(call(owner, delete(BASE + "/" + inside)), "先把文件删掉");
        assertBusinessError(call(owner, delete(BASE + "/folders/" + parent)), 400, 400, null, "文件夹内还有子文件夹，请先清空后再删除",
                "夹里还有子文件夹");
        assertOk(call(owner, delete(BASE + "/folders/" + child)), "删子文件夹");
        assertOk(call(owner, delete(BASE + "/folders/" + parent)), "删空了的文件夹");
        assertFalse(ids(assertOk(call(owner, get(BASE + "/folders").param("scope", "private")), "删之后的文件夹树").path("data"))
                .contains(parent), "树上没有了");
    }

    @Test
    void creatingAFolder_isLogged_underItsName() throws Exception {
        long logs = logCount(owner);

        long folder = createFolder(owner, "记日志的夹", 0L);

        assertEquals(logs + 1, logCount(owner), "新建文件夹进操作日志");
        // 【OPERATION-LOG-DETAIL-FIX-DELTA-20261212】详情是文件夹名称（名单里补了 getFolderName）；12-11 时取不到，是空串
        assertLatestLog(owner, "文件", "创建", folderNameOf(folder), "新建文件夹");
    }

    // ==================== 视频预览（2026-12-12 补的行为钉） ====================

    @Test
    void preview_refusesAFileThatIsNotAVideo_with415() throws Exception {
        long txt = upload(owner, "不是视频.txt", "文字", "private", null);

        MockHttpServletResponse response = perform(owner, get(BASE + "/" + txt + "/preview")).getResponse();

        assertEquals(415, response.getStatus(), "非视频：415");
        assertEquals(0, response.getContentAsByteArray().length, "415 不带正文");
    }

    @Test
    void preview_refusesAFakeVideo_with503_andDoesNotLeakTheOriginal() throws Exception {
        int cached = previewCacheFiles();
        byte[] fake = "这只是一段文字，不是视频".getBytes(StandardCharsets.UTF_8);
        long mp4 = uploadVideo(owner, "假视频.mp4", fake);

        MockHttpServletResponse response = perform(owner, get(BASE + "/" + mp4 + "/preview")).getResponse();

        // 扩展名对得上，所以走到了转码那一步；转码失败应用回 503，不把原文件发出去（PATH 里没有 ffmpeg 也是这个结果）
        assertEquals(503, response.getStatus(), "转码失败：503");
        assertEquals(0, response.getContentAsByteArray().length, "503 不带正文：原文件的字节没有泄露");
        assertEquals(cached, previewCacheFiles(), "失败的转码不留缓存文件");
    }

    @Test
    void preview_ofARealVideo_isAClipOfAtMostFiveSecondsWithoutSound_andAskingAgainSendsTheCachedCopy() throws Exception {
        int cached = previewCacheFiles();
        long mp4 = uploadVideo(owner, "预览源.mp4", Mp4Probe.previewSource());

        MockHttpServletResponse first = perform(owner, get(BASE + "/" + mp4 + "/preview")).getResponse();

        // 【2026-12-12 修，VIDEO-PREVIEW-FIX-DELTA】以前应用让 ffmpeg 把转码结果写进一个叫 preview-xxxx.tmp 的临时文件、又没有指定输出格式，
        // ffmpeg 按后缀认不出 .tmp，报错退出，应用回 503——视频预览从来没有成功过（修之前这条用例钉的就是那个 503）。
        // 现在：200、video/mp4、不超过 5 秒、没有声音（源片 7 秒、带一条音轨）。PATH 里没有 ffmpeg 的机器上会是 503，先查这个
        assertEquals(200, first.getStatus(), "真的视频：200");
        assertEquals("video/mp4", first.getContentType());
        byte[] clip = first.getContentAsByteArray();
        assertTrue(clip.length > 0, "有正文");
        assertTrue(Mp4Probe.seconds(clip) <= 5.0, "不超过 5 秒，实际 " + Mp4Probe.seconds(clip));
        assertEquals(0, Mp4Probe.audioTracks(clip), "没有声音");
        assertEquals(cached + 1, previewCacheFiles(), "转好一份缓存");

        // 再问一次发的必须是缓存的那一份。缓存名认的是源文件的大小 + 修改时间：把源文件换成同样大小的乱码、修改时间照旧，
        // 这时再转一遍只可能失败——还能拿回同一份字节，说明发的是缓存、没有再转
        Path source = ENV.uploadDir().resolve(ossKeyOf(mp4));
        java.nio.file.attribute.FileTime mtime = Files.getLastModifiedTime(source);
        byte[] garbage = new byte[(int) Files.size(source)];
        Arrays.fill(garbage, (byte) 0x5A);
        Files.write(source, garbage);
        Files.setLastModifiedTime(source, mtime);

        MockHttpServletResponse second = perform(owner, get(BASE + "/" + mp4 + "/preview")).getResponse();

        assertEquals(200, second.getStatus(), "再问一次：200");
        assertArrayEquals(clip, second.getContentAsByteArray(), "再问一次发的是缓存的那一份");
        assertEquals(cached + 1, previewCacheFiles(), "缓存还是那一份，没有多出来");
    }

    @Test
    void preview_sharesTheDownloadPermission_andAMissingFileIs404() throws Exception {
        long mp4 = uploadVideo(owner, "给不了别人的.mp4", new byte[]{1, 2, 3});   // 权限先于一切，字节是什么不要紧

        assertDeniedByPermission(call(outsider, get(BASE + "/" + mp4 + "/preview")), "没有权限码的人取预览");
        assertEquals(403, perform(mate, get(BASE + "/" + mp4 + "/preview")).getResponse().getStatus(),
                "有权限码、但这个文件不是他的、也没分享给他：403（和下载同源）");
        assertEquals(404, perform(owner, get(BASE + "/" + UNKNOWN + "/preview")).getResponse().getStatus(), "文件不存在：404");
        assertEquals(401, callWithoutLogin(get(BASE + "/" + mp4 + "/preview")).status(), "没登录：401");
    }

    // ==================== 存储空间、分片上传、下载令牌 ====================

    @Test
    void storageInfo_equalsTheService_applyInfoAddsWhetherAnApplicationIsPending() throws Exception {
        assertDataEqualsService(owner, call(owner, get(BASE + "/storage")), () -> service().getStorageInfo(owner), "读存储空间");

        Map<String, Object> expected = new LinkedHashMap<>(asUser(owner, () -> userService().storageApplyInfo(owner)));
        expected.put("pending", false);
        assertSameJson(treeOf(expected), assertOk(call(owner, get(BASE + "/storage/apply-info")), "读申请面板").path("data"),
                "申请面板 = 服务给的 + 「在途」标记");
    }

    @Test
    void chunkUpload_piecesTheBytesBackTogether() throws Exception {
        byte[] bytes = new byte[FileChunkUploadService.CHUNK_SIZE + 1000];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) (i * 31);
        }
        JsonNode init = assertOk(call(owner, json(post(BASE + "/chunk/init"), Map.of(
                "fileName", "分片的.txt", "fileSize", bytes.length, "scope", "private"))), "开始分片上传").path("data");
        String uploadId = init.path("uploadId").asString();
        assertFalse(init.path("instant").asBoolean(), "第一次传，不是秒传");
        assertEquals(2, init.path("totalChunks").asInt(), "按分片大小切成两片");
        assertEquals(FileChunkUploadService.CHUNK_SIZE, init.path("chunkSize").asInt(), "每片多大");

        assertBusinessError(call(owner, multipart(BASE + "/chunk/" + uploadId)
                .file(new MockMultipartFile("chunk", "2.part", "application/octet-stream", new byte[]{1})).param("index", "2")),
                400, 400, null, "分片序号越界", "序号超出片数");
        assertBusinessError(call(owner, post(BASE + "/chunk/" + uploadId + "/complete")),
                400, 400, null, "分片不完整，请继续上传", "一片都没传就想完成");

        JsonNode put = assertOk(call(owner, multipart(BASE + "/chunk/" + uploadId)
                .file(new MockMultipartFile("chunk", "0.part", "application/octet-stream",
                        Arrays.copyOfRange(bytes, 0, FileChunkUploadService.CHUNK_SIZE)))
                .param("index", "0")), "传第一片").path("data");
        assertEquals(1, put.path("received").asInt(), "收到一片");
        assertOk(call(owner, multipart(BASE + "/chunk/" + uploadId)
                .file(new MockMultipartFile("chunk", "1.part", "application/octet-stream",
                        Arrays.copyOfRange(bytes, FileChunkUploadService.CHUNK_SIZE, bytes.length)))
                .param("index", "1")), "传第二片");

        JsonNode made = assertOk(call(owner, post(BASE + "/chunk/" + uploadId + "/complete")), "完成").path("data");
        long id = made.path("id").asLong();
        rememberFile(id);
        assertEquals("分片的.txt", made.path("fileName").asString(), "文件名取开始时给的那个");
        assertEquals((long) bytes.length, made.path("fileSize").asLong(), "大小是整份的");
        assertArrayEquals(bytes, downloadedBytes(owner, id), "拼回来的字节和原来一字不差");
    }

    @Test
    void downloadToken_handsOutAToken_onlyToThoseWhoMayDownload() throws Exception {
        JsonNode data = assertOk(call(owner, get(BASE + "/download-token")), "取下载令牌").path("data");

        assertFalse(data.path("token").asString().isEmpty(), "发了一个令牌");
        assertDeniedByPermission(call(outsider, get(BASE + "/download-token")), "没有权限码的人取下载令牌");
    }

    // ==================== 拒绝 ====================

    @Test
    void aUserWithoutThePermissionCode_isDenied_andWithoutALoginItIs401() throws Exception {
        long mine = upload(owner, "无权限用例的.txt", "甲", "private", null);

        assertDeniedByPermission(call(outsider, get(LIST).param("scope", "private")), "没有权限码的人调文件列表");
        assertDeniedByPermission(call(outsider, get(BASE + "/folders").param("scope", "private")), "没有权限码的人读文件夹树");
        assertDeniedByPermission(call(outsider, uploadRequest("无权限建不出.txt", new byte[]{1}, "private", null)), "没有权限码的人上传");
        assertDeniedByPermission(call(outsider, get(BASE + "/download/" + mine)), "没有权限码的人按编号下载");
        assertDeniedByPermission(call(outsider, get(BASE + "/" + mine + "/versions")), "没有权限码的人读版本列表");
        assertDeniedByPermission(call(outsider, rename(mine, "x")), "没有权限码的人改名");
        assertDeniedByPermission(call(outsider, json(post(BASE + "/" + mine + "/share"), Map.of("userIds", List.of(owner)))),
                "没有权限码的人分享");
        assertDeniedByPermission(call(outsider, folderRequest("无权限建不出", "private", 0L)), "没有权限码的人建文件夹");
        assertDeniedByPermission(call(outsider, get(BASE + "/storage")), "没有权限码的人读存储空间");
        assertDeniedByPermission(call(outsider, get(BASE + "/shared-to-me")), "没有权限码的人读「分享给我的」");

        assertEquals(401, callWithoutLogin(get(LIST).param("scope", "private")).status(), "不登录：401");
        assertEquals(401, callWithoutLogin(get(BASE + "/download/" + UNKNOWN)).status(), "不登录按编号下载：401");
    }

    @Test
    void aUserWithDenyRules_isStoppedByTheActionGuardOnUploadCreateDeleteAndDownload() throws Exception {
        long own = fixtureFileOf(denied, "IT夹具-" + fx.tag() + "-守卫的.txt", "守卫用例的内容");
        long before = count("SELECT COUNT(*) FROM " + TABLE);
        long foldersBefore = count("SELECT COUNT(*) FROM " + FOLDERS);

        assertDeniedByGuard(call(denied, uploadRequest("守卫传不上.txt", new byte[]{1}, "private", null)), "upload", "配了禁止上传的人上传");
        assertDeniedByGuard(call(denied, folderRequest("守卫建不出", "private", 0L)), "create", "配了禁止新建的人建文件夹");
        assertDeniedByGuard(call(denied, delete(BASE + "/" + own)), "delete", "配了禁止删除的人删文件");

        assertEquals(before, count("SELECT COUNT(*) FROM " + TABLE), "被守卫拦下的那次上传没有执行");
        assertEquals(foldersBefore, count("SELECT COUNT(*) FROM " + FOLDERS), "被守卫拦下的那次建夹没有执行");
        assertEquals(0, deletedOf(own), "被守卫拦下的那次删除没有执行");

        // 下载类的三个方法在守卫那里算「导出」。按存储键下载的方法声明的是 ResponseEntity，按编号 / 按版本下载的两个声明的是 void——
        // 修之前前一个是 403、后两个是空的 200；现在守卫抛业务异常、由全局异常处理统一回 403，三个是一样的
        // （ACTION-GUARD-403-FIX-DELTA-20261212）。版本号给的是一个不存在的：守卫在方法体之前就拦了，到不了「版本不存在」那一步
        assertDeniedByGuard(call(denied, get(BASE + "/download/" + ossKeyOf(own))), "export", "配了禁止导出的人按存储键下载");
        assertDeniedByGuard(call(denied, get(BASE + "/download/" + own)), "export", "配了禁止导出的人按编号下载");
        assertDeniedByGuard(call(denied, get(BASE + "/" + own + "/versions/1/download")), "export", "配了禁止导出的人按版本下载");
    }

    @Test
    void aUserWithDenyRules_isAlsoStoppedOnTheTenWritesTheGuardUsedToMiss() throws Exception {
        long own = fixtureFileOf(denied, "IT夹具-" + fx.tag() + "-守卫改名的.txt", "守卫用例的内容");
        long folder = createFolder(owner, "守卫改不了名的夹", 0L);
        long versions = count("SELECT COUNT(*) FROM biz_file_version");
        long shares = count("SELECT COUNT(*) FROM biz_file_share");
        long sessions = count("SELECT COUNT(*) FROM biz_upload_session");

        // 【ACTION-GUARD-COVERAGE-DELTA-20261212】这十个方法的名字不在守卫认的前缀里，之前配了规则也管不着
        // （改名那一条 12-11 钉的是「照样能改」）；现在方法上标了 @ActionGuard。该带的参数、请求体都带上了——参数解析在守卫之前，
        // 缺了会先报 400；编号给一个不存在的没关系：守卫在方法体之前就拦了
        assertDeniedByGuard(call(denied, rename(own, "守卫改不了名")), "edit", "配了禁止编辑的人改文件名");
        assertDeniedByGuard(call(denied, json(put(BASE + "/folders/" + folder), Map.of("folderName", "守卫改不了名"))), "edit",
                "配了禁止编辑的人改文件夹名");
        assertDeniedByGuard(call(denied, multipart(BASE + "/" + own + "/replace").file(part("守卫换不上.txt", "新内容"))), "edit",
                "配了禁止编辑的人替换文件");
        assertDeniedByGuard(call(denied, post(BASE + "/" + own + "/versions/1/rollback")), "edit", "配了禁止编辑的人回滚版本");
        assertDeniedByGuard(call(denied, json(post(BASE + "/" + own + "/share"), Map.of("userIds", List.of(mate)))), "edit",
                "配了禁止编辑的人分享文件");
        assertDeniedByGuard(call(denied, json(post(BASE + "/batch-delete"), Map.of("ids", List.of(own)))), "delete",
                "配了禁止删除的人批量删除");
        assertDeniedByGuard(call(denied, json(post(BASE + "/batch-download"), Map.of("ids", List.of(own)))), "export",
                "配了禁止导出的人批量下载");
        assertDeniedByGuard(call(denied, json(post(BASE + "/chunk/init"), Map.of("fileName", "守卫传不上.bin", "fileSize", 1))),
                "upload", "配了禁止上传的人开始分片上传");
        assertDeniedByGuard(call(denied, multipart(BASE + "/chunk/no-such-session")
                .file(new MockMultipartFile("chunk", "1", "text/plain", new byte[]{1})).param("index", "0")),
                "upload", "配了禁止上传的人传分片");
        assertDeniedByGuard(call(denied, post(BASE + "/chunk/no-such-session/complete")), "upload", "配了禁止上传的人合并分片");

        assertEquals("IT夹具-" + fx.tag() + "-守卫改名的.txt", fileNameOf(own), "被拦下的那次改文件名没有执行");
        assertEquals("IT夹具-" + fx.tag() + "-守卫改不了名的夹", folderNameOf(folder), "被拦下的那次改文件夹名没有执行");
        assertEquals(0, deletedOf(own), "被拦下的那次批量删除没有执行");
        assertEquals(versions, count("SELECT COUNT(*) FROM biz_file_version"), "被拦下的替换、回滚没有留下版本");
        assertEquals(shares, count("SELECT COUNT(*) FROM biz_file_share"), "被拦下的分享没有落库");
        assertEquals(sessions, count("SELECT COUNT(*) FROM biz_upload_session"), "被拦下的分片上传没有开始");
    }

    // ==================== 夹具与取数 ====================

    private static MockMultipartFile part(String name, String text) {
        return new MockMultipartFile("file", name, "text/plain", text.getBytes(StandardCharsets.UTF_8));
    }

    private static MockMultipartHttpServletRequestBuilder uploadRequest(String name, byte[] bytes, String scope, Long folderId) {
        MockMultipartHttpServletRequestBuilder request = multipart(BASE + "/upload")
                .file(new MockMultipartFile("file", name, "text/plain", bytes)).param("scope", scope);
        if (folderId != null) {
            request.param("folderId", String.valueOf(folderId));
        }
        return request;
    }

    private MockHttpServletRequestBuilder rename(long id, String fileName) {
        return json(put(BASE + "/" + id + "/rename"), Map.of("fileName", fileName));
    }

    private MockHttpServletRequestBuilder folderRequest(String name, String type, long parentId) {
        return json(post(BASE + "/folders"), Map.of("folderName", name, "folderType", type, "parentId", parentId));
    }

    /** 经接口上传一个文本文件（断言成功），登记收尾时删。返回它的编号 */
    private long upload(long userId, String name, String text, String scope, Long folderId) throws Exception {
        return uploadBytes(userId, name, text.getBytes(StandardCharsets.UTF_8), scope, folderId).path("id").asLong();
    }

    /** 经接口上传一个文件（断言成功），登记收尾时删。返回响应里的数据 */
    private JsonNode uploadBytes(long userId, String name, byte[] bytes, String scope, Long folderId) throws Exception {
        JsonNode data = assertOk(call(userId, uploadRequest(name, bytes, scope, folderId)), "上传").path("data");
        rememberFile(data.path("id").asLong());
        return data;
    }

    private void rememberFile(long id) {
        fx.cleanupLater(TABLE, id);
        madeFiles.add(id);
    }

    /** 夹具直接插一行文件台账，再把字节放到它指的位置（守卫用例要一个「这个人自己上传的」文件，而他传不了）。返回编号 */
    private long fixtureFileOf(long userId, String name, String text) throws Exception {
        long id = fx.file(userId, "private", name, LocalDateTime.of(2026, 1, 1, 0, 0));
        Path stored = ENV.uploadDir().resolve(ossKeyOf(id));
        Files.createDirectories(stored.getParent());
        Files.writeString(stored, text, StandardCharsets.UTF_8);
        return id;
    }

    /** 经接口建一个文件夹（断言成功），登记收尾时删。名字自动带上标记。返回它的编号——接口不带数据回传，按名字从库里找 */
    private long createFolder(long userId, String name, long parentId) throws Exception {
        return createFolder(userId, name, "private", parentId);
    }

    /** 同上，类型由调用方给（公共夹只有管理员、负责人建得出来） */
    private long createFolder(long userId, String name, String type, long parentId) throws Exception {
        String fullName = "IT夹具-" + fx.tag() + "-" + name;
        assertOk(call(userId, folderRequest(fullName, type, parentId)), "建一个文件夹");
        long id = appJdbc.queryForObject("SELECT id FROM " + FOLDERS + " WHERE folder_name = ?", Long.class, fullName);
        fx.cleanupLater(FOLDERS, id);
        return id;
    }

    /** 经接口上传一个视频（断言成功），登记收尾时删。返回它的编号 */
    private long uploadVideo(long userId, String name, byte[] bytes) throws Exception {
        JsonNode data = assertOk(call(userId, multipart(BASE + "/upload")
                .file(new MockMultipartFile("file", name, "video/mp4", bytes)).param("scope", "private")), "上传视频").path("data");
        rememberFile(data.path("id").asLong());
        return data.path("id").asLong();
    }

    /** 预览缓存目录里的预览文件数（缩略图缓存也在这个目录里，不数）。同一个进程里别的用例可能也生成过，所以只比前后的差 */
    private static int previewCacheFiles() throws IOException {
        try (Stream<Path> files = Files.list(ENV.thumbnailDir())) {
            return (int) files.filter(path -> {
                String name = path.getFileName().toString();
                return name.startsWith("preview-") && name.endsWith(".mp4");
            }).count();
        }
    }

    /** 这个人按地址取回来的字节（按编号） */
    private byte[] downloadedBytes(long userId, long id) throws Exception {
        return perform(userId, get(BASE + "/download/" + id)).getResponse().getContentAsByteArray();
    }

    /** 这个人按地址取回来的文本 */
    private String downloaded(long userId, String path) throws Exception {
        return perform(userId, get(path)).getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    /** 一个压缩包里有几个条目 */
    private static int zipEntries(byte[] zip) throws Exception {
        int entries = 0;
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry entry = in.getNextEntry(); entry != null; entry = in.getNextEntry()) {
                if (!entry.isDirectory()) {
                    entries++;
                }
            }
        }
        return entries;
    }

    private String ossKeyOf(long id) {
        return appJdbc.queryForObject("SELECT oss_key FROM " + TABLE + " WHERE id = ?", String.class, id);
    }

    private String fileNameOf(long id) {
        return appJdbc.queryForObject("SELECT file_name FROM " + TABLE + " WHERE id = ?", String.class, id);
    }

    private int deletedOf(long id) {
        return appJdbc.queryForObject("SELECT deleted FROM " + TABLE + " WHERE id = ?", Integer.class, id);
    }

    private String folderNameOf(long id) {
        return appJdbc.queryForObject("SELECT folder_name FROM " + FOLDERS + " WHERE id = ?", String.class, id);
    }

    private long storageUsedOf(long userId) {
        return appJdbc.queryForObject("SELECT storage_used FROM sys_user WHERE id = ?", Long.class, userId);
    }

    private String realNameOf(long userId) {
        return appJdbc.queryForObject("SELECT real_name FROM sys_user WHERE id = ?", String.class, userId);
    }

    /** 一页数据里的记录（分页对象的 records） */
    private static JsonNode records(JsonNode body) {
        return body.path("data").path("records");
    }

    /** 记录里 field 这一栏等于 value 的那一条（没有的话是空节点） */
    private static JsonNode rowWhere(JsonNode rows, String field, long value) {
        for (JsonNode row : rows) {
            if (row.path(field).asLong() == value) {
                return row;
            }
        }
        return tools.jackson.databind.node.MissingNode.getInstance();
    }

    /** 树里编号为 id 的那个节点（连嵌套的一起找） */
    private static JsonNode nodeOf(JsonNode tree, long id) {
        for (JsonNode node : tree) {
            if (node.path("id").asLong() == id) {
                return node;
            }
            JsonNode deeper = nodeOf(node.path("children"), id);
            if (!deeper.isMissingNode()) {
                return deeper;
            }
        }
        return tools.jackson.databind.node.MissingNode.getInstance();
    }

    private FileService service() {
        return applicationContext.getBean(FileService.class);
    }

    private SysUserService userService() {
        return applicationContext.getBean(SysUserService.class);
    }
}
