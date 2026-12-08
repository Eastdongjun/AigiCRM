package com.aigicrm.module.common.controller;

import com.aigicrm.common.Result;
import com.aigicrm.module.common.service.PersonPickerService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * 统一选人接口。【PERSON-PICKER-DELTA-20261208】
 *
 * <p>接口无 @PreAuthorize（登录即可，SecurityConfig anyRequest().authenticated）。选人的候选集「当前集团的在用成员、
 * 去掉服务账号」在 {@link PersonPickerService} 里强制，前端传不进来任何范围条件——
 * 这里只做参数归一：页签只能是约定里的几个、编号集合有上限、不是编号的令牌丢掉。</p>
 */
@RestController
@RequestMapping("/api/common/picker")
@RequiredArgsConstructor
public class PersonPickerController {

    private final PersonPickerService pickerService;

    /** 打开选人时调一次：要不要显示账号、三个快捷页签各有几个人、组织树 */
    @GetMapping("/context")
    public Result<PersonPickerService.Context> context(
            @RequestParam(defaultValue = "false") boolean includeSelf,
            @RequestParam(required = false) String excludeIds) {
        return Result.ok(pickerService.context(includeSelf,
                parseIds(excludeIds, PersonPickerService.MAX_ID_COUNT)));
    }

    /**
     * 候选列表与搜索。
     * <ul>
     *   <li>{@code tab}：all（默认）/ recent / dept / sub / org；</li>
     *   <li>{@code deptId}：tab=org 时看哪个部门（含下级）；</li>
     *   <li>{@code keyword}：姓名、拼音；有权限的人还能用账号；</li>
     *   <li>{@code ids}：按编号回显（编辑时已经选好的人），带了它就只做回显——哪怕里面一个合法编号都没有，也返回空，不退回候选列表；</li>
     *   <li>{@code excludeIds}：要排除的人（比如转移客户时排除现任负责人）；</li>
     *   <li>{@code includeSelf}：含不含本人，默认不含；</li>
     *   <li>{@code current} / {@code size}：分页，一页最多 200。</li>
     * </ul>
     */
    @GetMapping("/users")
    public Result<PersonPickerService.Page> users(
            @RequestParam(defaultValue = PersonPickerService.TAB_ALL) String tab,
            @RequestParam(required = false) Long deptId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String ids,
            @RequestParam(required = false) String excludeIds,
            @RequestParam(defaultValue = "false") boolean includeSelf,
            @RequestParam(defaultValue = "1") int current,
            @RequestParam(defaultValue = "50") int size) {
        if (!PersonPickerService.TABS.contains(tab)) {
            return Result.error(400, "tab 只能是 all / recent / dept / sub / org");
        }
        return Result.ok(pickerService.users(new PersonPickerService.Query(
                ids != null && !ids.isBlank(), tab, deptId, keyword,
                parseIds(ids, PersonPickerService.MAX_ID_COUNT),
                parseIds(excludeIds, PersonPickerService.MAX_ID_COUNT),
                includeSelf, current, size)));
    }

    /** 记「最近」：点「确定」才调，只写当前登录人自己的记录 */
    @PostMapping("/recent")
    public Result<Boolean> recordRecent(@RequestBody RecentRequest body) {
        List<Long> picked = body == null || body.userIds() == null ? List.of() : body.userIds();
        return Result.ok(pickerService.recordRecent(picked.stream().filter(Objects::nonNull).toList()) > 0);
    }

    /** 「最近」的请求体 */
    public record RecentRequest(List<Long> userIds) {
    }

    /** 逗号分隔的编号串 → 去重、保序的集合；不是编号的令牌丢掉；超过上限的截掉 */
    static Set<Long> parseIds(String raw, int max) {
        if (raw == null || raw.isBlank()) {
            return Set.of();
        }
        Set<Long> out = new LinkedHashSet<>();
        for (String token : raw.split(",")) {
            if (out.size() >= max) {
                break;
            }
            Long id = parseId(token.trim());
            if (id != null) {
                out.add(id);
            }
        }
        return out;
    }

    /** 是编号就返回；不是编号的令牌（前端传错、被人乱拼）返回 null，不让它变成 500 */
    private static Long parseId(String token) {
        if (token.isEmpty()) {
            return null;
        }
        try {
            return Long.valueOf(token);
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
