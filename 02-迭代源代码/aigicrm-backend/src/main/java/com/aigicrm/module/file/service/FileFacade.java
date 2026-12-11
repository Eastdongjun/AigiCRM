package com.aigicrm.module.file.service;

import com.aigicrm.common.BusinessException;
import com.aigicrm.module.file.dto.BizFileFolderRequest;
import com.aigicrm.module.file.dto.BizFileFolderResponse;
import com.aigicrm.module.file.dto.BizFileResponse;
import com.aigicrm.module.file.entity.BizFile;
import com.aigicrm.module.file.entity.BizFileFolder;
import com.aigicrm.security.SecurityUtils;
import com.baomidou.mybatisplus.core.metadata.IPage;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 文件接口里碰实体的那几个的门面（CONTROLLER-ENTITY-CLEANUP-DELTA-20261210）：
 * 入参、出参和实体之间做转换，原来控制器里落在实体上的那点逻辑（上传时法布施空间的落夹规则、空文件的兜底）原样搬到这里，
 * 让控制器不直接用实体。原来的 {@link FileService} 不动；其余接口本来就不碰实体，控制器照旧直接问服务。
 */
@Service
@RequiredArgsConstructor
public class FileFacade {

    private final FileService fileService;
    /** 【FILE-FABU-FOLDER-001】法布施系统夹解析(书籍/分享心得上传路由) */
    private final FabushiFolderService fabushiFolderService;

    // ====== 文件夹 ======

    public List<BizFileFolderResponse> getFolderTree(String scope, Long userId) {
        return toFolderResponses(fileService.getFolderTree(scope, userId));
    }

    public void createFolder(BizFileFolderRequest folder) {
        fileService.createFolder(toEntity(folder));
    }

    // ====== 文件 ======

    public IPage<BizFileResponse> pageFiles(int current, int size, Long folderId, String scope, String keyword, Long userId) {
        return convert(fileService.pageFiles(current, size, folderId, scope, keyword, userId));
    }

    public IPage<BizFileResponse> pageSharedToMe(int current, int size, String keyword) {
        return convert(fileService.pageSharedToMe(current, size, keyword));
    }

    public BizFileResponse upload(MultipartFile file, Long folderId, String scope) {
        // 【六层验收 2026-11-08】空body 500 修复：非 multipart/缺 file part 由 GlobalExceptionHandler
        // 统一回 400，此处再兜底空文件(防 0 字节/空 part 继续走落盘链路)
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请选择要上传的文件");
        }
        // FILE-FABU-FOLDER-001 法布施空间的上传落夹由服务端按通道决定。附件通道不带夹时落到
        // 分享心得系统夹。书籍系统夹只开放给书目管理挂载动作对应的权限。法布施空间不接受
        // 其他任何文件夹编号。
        if ("fabushi".equals(scope)) {
            if (folderId == null) {
                folderId = fabushiFolderService.shareFolderId();
            } else if (fabushiFolderService.isSystemFolder(folderId)) {
                Long bookId = fabushiFolderService.bookFolderId();
                if (bookId.equals(folderId) && !SecurityUtils.hasAuthority("fabushi:book:manage")) {
                    throw new BusinessException(403, "书籍文件夹仅限书目管理挂载 PDF 上传");
                }
            } else {
                throw new BusinessException(400, "法布施空间仅接受系统文件夹（书籍/分享心得）");
            }
        }
        return toResponse(fileService.upload(file, folderId, scope));
    }

    /** 【文件权限体系 Task 6】覆盖替换：multipart file，版本+1（细粒度动作 replace 在 service 层 checkFile(P_REPLACE)） */
    public BizFileResponse replaceFile(Long id, MultipartFile file) {
        // 【六层验收 2026-11-08】空body 500 修复：非 multipart/缺 file part 由 GlobalExceptionHandler
        // 统一回 400，此处再兜底空文件(防 0 字节/空 part 继续走替换落盘链路)
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "请选择要替换的文件");
        }
        return toResponse(fileService.replaceFile(id, file));
    }

    /** 回滚到指定版本(当前内容先归档不丢) */
    public BizFileResponse rollbackToVersion(Long id, Integer versionNo) {
        return toResponse(fileService.rollbackToVersion(id, versionNo));
    }

    /** 匿名公开下载用的那一行台账。查不到回 null */
    public BizFileResponse publicFileByKey(String fileKey) {
        return toResponse(fileService.getPublicFileByKey(fileKey));
    }

    /**
     * 按存储键取到的文件，和这个人能不能下载它。查不到回 null。
     * 先取文件、再拿取到的这一个去问能不能下载——和原来控制器里的顺序、交给服务的对象都一样。
     */
    public KeyedFile keyedFileFor(String fileKey, Long userId) {
        BizFile file = fileService.getFileByKey(fileKey);
        if (file == null) {
            return null;
        }
        return new KeyedFile(toResponse(file), fileService.canDownloadFile(file, userId));
    }

    /** 按存储键取到的文件和「这个人能不能下载」 */
    public record KeyedFile(BizFileResponse file, boolean downloadable) {
    }

    /** 下面是转换。null 进 null 出；公开静态，钉直接调它们（文件、文件夹各一套，按参数区分） */
    public static BizFileFolder toEntity(BizFileFolderRequest request) {
        if (request == null) {
            return null;
        }
        BizFileFolder entity = new BizFileFolder();
        entity.setId(request.getId());
        entity.setParentId(request.getParentId());
        entity.setFolderName(request.getFolderName());
        entity.setFolderType(request.getFolderType());
        entity.setOwnerId(request.getOwnerId());
        entity.setOrgId(request.getOrgId());
        entity.setSortOrder(request.getSortOrder());
        entity.setDownloadable(request.getDownloadable());
        entity.setCreatedAt(request.getCreatedAt());
        entity.setDeleted(request.getDeleted());
        entity.setDeletedAt(request.getDeletedAt());
        entity.setDeletedBy(request.getDeletedBy());
        entity.setChildren(request.getChildren() == null ? null
                : request.getChildren().stream().map(FileFacade::toEntity).toList());
        entity.setFileCount(request.getFileCount());
        entity.setPerms(request.getPerms());
        entity.setFolderActions(request.getFolderActions());
        return entity;
    }

    public static BizFileResponse toResponse(BizFile file) {
        if (file == null) {
            return null;
        }
        BizFileResponse response = new BizFileResponse();
        response.setId(file.getId());
        response.setFolderId(file.getFolderId());
        response.setFileName(file.getFileName());
        response.setFileSize(file.getFileSize());
        response.setFileType(file.getFileType());
        response.setOssKey(file.getOssKey());
        response.setOssUrl(file.getOssUrl());
        response.setFileScope(file.getFileScope());
        response.setUploaderId(file.getUploaderId());
        response.setOrgId(file.getOrgId());
        response.setCreatedAt(file.getCreatedAt());
        response.setUpdatedAt(file.getUpdatedAt());
        response.setVersion(file.getVersion());
        response.setReplaceBy(file.getReplaceBy());
        response.setReplacedAt(file.getReplacedAt());
        response.setDeleted(file.getDeleted());
        response.setDeletedAt(file.getDeletedAt());
        response.setDeletedBy(file.getDeletedBy());
        response.setMd5(file.getMd5());
        response.setDeletedReason(file.getDeletedReason());
        response.setDeleteSource(file.getDeleteSource());
        response.setUploaderName(file.getUploaderName());
        response.setPerms(file.getPerms());
        return response;
    }

    public static BizFileFolderResponse toResponse(BizFileFolder folder) {
        if (folder == null) {
            return null;
        }
        BizFileFolderResponse response = new BizFileFolderResponse();
        response.setId(folder.getId());
        response.setParentId(folder.getParentId());
        response.setFolderName(folder.getFolderName());
        response.setFolderType(folder.getFolderType());
        response.setOwnerId(folder.getOwnerId());
        response.setOrgId(folder.getOrgId());
        response.setSortOrder(folder.getSortOrder());
        response.setDownloadable(folder.getDownloadable());
        response.setCreatedAt(folder.getCreatedAt());
        response.setDeleted(folder.getDeleted());
        response.setDeletedAt(folder.getDeletedAt());
        response.setDeletedBy(folder.getDeletedBy());
        response.setChildren(folder.getChildren() == null ? null : toFolderResponses(folder.getChildren()));
        response.setFileCount(folder.getFileCount());
        response.setPerms(folder.getPerms());
        response.setFolderActions(folder.getFolderActions());
        return response;
    }

    /** 就在服务给的那个分页对象上把记录换掉（MyBatis-Plus 自带的 convert）：分页对象本身原样发出去，外面这层的 JSON 不变 */
    private static IPage<BizFileResponse> convert(IPage<BizFile> page) {
        return page == null ? null : page.convert(file -> toResponse(file));
    }

    private static List<BizFileFolderResponse> toFolderResponses(List<BizFileFolder> folders) {
        if (folders == null) {
            return null;
        }
        return folders.stream().map(folder -> toResponse(folder)).toList();
    }
}
