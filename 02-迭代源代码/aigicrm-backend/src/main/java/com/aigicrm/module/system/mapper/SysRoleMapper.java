package com.aigicrm.module.system.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.aigicrm.module.system.entity.SysRole;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import java.util.List;

public interface SysRoleMapper extends BaseMapper<SysRole> {

    @Select("SELECT r.* FROM sys_role r JOIN sys_user_role ur ON r.id = ur.role_id " +
            "WHERE ur.user_id = #{userId} AND r.status = 1")
    List<SysRole> selectRolesByUserId(@Param("userId") Long userId);

    /** 按角色查启用用户 id（权限缓存 evictByRole 反查用——**不过滤角色状态**，停用角色的用户也要 evict）。
     *  ⚠️ 与 {@link #selectActiveUserIdsByRoleId} 语义刻意不同(本方法含停用角色用户), 勿合并为同一参数化查询——
     *  合并会破坏 evict 语义。 */
    @Select("SELECT u.id FROM sys_user u INNER JOIN sys_user_role ur ON ur.user_id = u.id " +
            "WHERE ur.role_id = #{roleId} AND u.status = 1 AND u.deleted = 0")
    List<Long> selectUserIdsByRoleId(@Param("roleId") Long roleId);

    /** 【安全 2026-08-11 P1 关联修复】按角色查启用用户 id（审批 ROLE 审批人解析用），
     *  过滤 sys_role.status=1——停用角色不再产生审批人，避免"停用角色即失效"语义在审批链未闭环。
     *  ⚠️ 与 {@link #selectUserIdsByRoleId} 语义刻意不同(本方法仅启用角色用户), 勿合并。 */
    @Select("SELECT u.id FROM sys_user u INNER JOIN sys_user_role ur ON ur.user_id = u.id " +
            "INNER JOIN sys_role r ON ur.role_id = r.id AND r.status = 1 " +
            "WHERE ur.role_id = #{roleId} AND u.status = 1 AND u.deleted = 0")
    List<Long> selectActiveUserIdsByRoleId(@Param("roleId") Long roleId);

    /**
     * 【FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218】角色行悲观锁：文件类型默认授权（「文件权限」页）的保存、续期、删除
     * 在事务的第一条语句上锁角色行，同一角色的两个并行保存排队执行（页面每勾一下就并行发文件动作、文件夹动作两个请求）。
     * 与 RolePermScopeService.updateScopes 锁 role_code 行是同一种做法。sys_role 没有逻辑删除列，自定义 SQL 不必带 deleted = 0。
     */
    @Select("SELECT * FROM sys_role WHERE id = #{id} FOR UPDATE")
    SysRole selectByIdForUpdate(@Param("id") Long id);
}
