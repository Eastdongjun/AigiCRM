package com.aigicrm.module.file.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.aigicrm.module.file.entity.BizFolderTypeDefault;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

public interface BizFolderTypeDefaultMapper extends BaseMapper<BizFolderTypeDefault> {

    /**
     * 【FILE-TYPE-DEFAULT-DUAL-WRITE-FIX-DELTA-20261218】按编号锁定读。续期、删除要先按编号看一眼主体是谁、锁上主体行以后
     * 再读这一行：锁定读读的是最新已提交的行，也不吃 MyBatis 一级缓存里加锁之前读到的旧值（同一个 selectById 第二次会命中缓存）。
     */
    @Select("SELECT * FROM biz_folder_type_default WHERE id = #{id} FOR UPDATE")
    BizFolderTypeDefault selectByIdForUpdate(@Param("id") Long id);
}
