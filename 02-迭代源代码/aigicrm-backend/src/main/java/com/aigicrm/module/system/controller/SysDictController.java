package com.aigicrm.module.system.controller;

import com.aigicrm.common.Result;
import com.aigicrm.module.system.dto.SysDictDataRequest;
import com.aigicrm.module.system.dto.SysDictDataResponse;
import com.aigicrm.module.system.dto.SysDictTypeRequest;
import com.aigicrm.module.system.dto.SysDictTypeResponse;
import com.aigicrm.module.system.service.SysDictFacade;
import com.aigicrm.module.system.service.SysDictService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/system/dict")
@RequiredArgsConstructor
public class SysDictController {

    private final SysDictFacade dictFacade;
    /** 模块下拉不碰实体，照旧直接问服务 */
    private final SysDictService dictService;

    // ===== 字典类型 =====

    @GetMapping("/types")
    @PreAuthorize("hasAuthority('system:config:view')")
    public Result<List<SysDictTypeResponse>> listTypes() {
        return Result.ok(dictFacade.listTypes());
    }

    /** 【2026-11-16】字典模块下拉：固定枚举，空模块也返回（新增类型时可选择） */
    @GetMapping("/modules")
    @PreAuthorize("hasAuthority('system:config:view')")
    public Result<List<java.util.Map<String, Object>>> modules() {
        return Result.ok(dictService.listModules());
    }

    @PreAuthorize("hasAuthority('system:config:edit')")
    @PostMapping("/types")
    public Result<Void> createType(@RequestBody SysDictTypeRequest type) {
        dictFacade.createType(type);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('system:config:edit')")
    @PutMapping("/types/{id}")
    public Result<Void> updateType(@PathVariable Long id, @RequestBody SysDictTypeRequest type) {
        dictFacade.updateType(id, type);
        return Result.ok();
    }

    @PreAuthorize("hasAuthority('system:config:edit')")
    @DeleteMapping("/types/{id}")
    public Result<Void> deleteType(@PathVariable Long id) {
        dictFacade.deleteType(id);
        return Result.ok();
    }

    // ===== 字典数据 =====
    // 【修复 FEAT-20260804-DICT-READ-SCOPE】listData/listDataByTypeId 是给普通业务表单(新增客户/
    // 四项服务/学分录入/公海等 7+ 个页面)读字典下拉选项用的，此前要求 system:config:view——这是"系统
    // 设置"模块的权限，销售员/行政等非管理岗角色只要没被额外补授权(通过菜单99这个 workaround)就会在打开
    // 新增客户等页面时,组件里 getDictData() 静默 403,但全局响应拦截器仍会弹出"没有访问权限,请联系管理
    // 员授权"的提示——这正是本次收到的生产报错。读字典值本质和读部门列表(system:depts,isAuthenticated
    // 即可)一样,是任何已登录用户都该能读的基础参考数据,不应该绑定管理员专属权限。改为仅要求登录态;
    // 字典类型/数据的增删改仍保持 system:config:view/edit 管理员权限不变。

    @GetMapping("/data/{dictCode}")
    @PreAuthorize("isAuthenticated()")
    public Result<List<SysDictDataResponse>> listData(@PathVariable String dictCode) {
        return Result.ok(dictFacade.listDataByCode(dictCode));
    }

    @GetMapping("/data/type/{typeId}")
    @PreAuthorize("isAuthenticated()")
    public Result<List<SysDictDataResponse>> listDataByTypeId(@PathVariable Long typeId) {
        return Result.ok(dictFacade.listDataByTypeId(typeId));
    }

    @PostMapping("/data")
    @PreAuthorize("hasAuthority('system:config:edit')")
    public Result<Void> createData(@RequestBody SysDictDataRequest data) {
        dictFacade.createData(data);
        return Result.ok();
    }

    @PutMapping("/data/{id}")
    @PreAuthorize("hasAuthority('system:config:edit')")
    public Result<Void> updateData(@PathVariable Long id, @RequestBody SysDictDataRequest data) {
        dictFacade.updateData(id, data);
        return Result.ok();
    }

    @DeleteMapping("/data/{id}")
    @PreAuthorize("hasAuthority('system:config:edit')")
    public Result<Void> deleteData(@PathVariable Long id) {
        dictFacade.deleteData(id);
        return Result.ok();
    }
}
