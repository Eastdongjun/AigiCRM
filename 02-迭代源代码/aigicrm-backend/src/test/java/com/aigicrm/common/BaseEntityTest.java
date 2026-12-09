package com.aigicrm.common;

import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.aigicrm.config.MybatisPlusConfig;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.reflection.SystemMetaObject;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.lang.reflect.Field;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.mock;

/**
 * 【优化执行计划 S2-2 2026-12-09】BaseEntity 的形状钉。
 *
 * <p>基类现在没有任何实体继承它（存量实体分批改继承另行安排）。字段名和填充注解是以后继承它的前提：
 * 列名要对得上现有的表（created_at / updated_at），填充要接上已经登记的填充器
 * {@link MybatisPlusConfig#metaObjectHandler()}（按字段名 createdAt / updatedAt 严格填充）。
 * 这里只认这三个字段——多一个字段，没有那一列的表插入时就会报错。</p>
 */
class BaseEntityTest {

    /** 继承基类的样例表 */
    @TableName("t_base_entity_probe")
    static class Probe extends BaseEntity {
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }

    /** 字段同名、但没有填充注解的样例表（存量实体 biz_approval 就是这样，时间由数据库默认值给） */
    @TableName("t_base_entity_plain")
    static class Plain {
        private Long id;
        private LocalDateTime createdAt;
        private LocalDateTime updatedAt;

        public Long getId() {
            return id;
        }

        public LocalDateTime getCreatedAt() {
            return createdAt;
        }

        public void setCreatedAt(LocalDateTime createdAt) {
            this.createdAt = createdAt;
        }

        public LocalDateTime getUpdatedAt() {
            return updatedAt;
        }

        public void setUpdatedAt(LocalDateTime updatedAt) {
            this.updatedAt = updatedAt;
        }
    }

    @BeforeAll
    static void initTableInfo() {
        // 单测环境没有 Spring 容器：严格填充要先有表信息才认得哪些字段带填充注解
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, Probe.class);
        TableInfoHelper.initTableInfo(assistant, Plain.class);
    }

    @Test
    void hasExactlyTheIdAndTheTwoTimestamps() {
        List<String> names = Arrays.stream(BaseEntity.class.getDeclaredFields()).map(Field::getName).toList();
        assertEquals(List.of("id", "createdAt", "updatedAt"), names);
        assertEquals(Long.class, typeOf("id"));
        assertEquals(LocalDateTime.class, typeOf("createdAt"));
        assertEquals(LocalDateTime.class, typeOf("updatedAt"));
    }

    @Test
    void idIsAnAutoIncrementPrimaryKey() throws NoSuchFieldException {
        TableId id = BaseEntity.class.getDeclaredField("id").getAnnotation(TableId.class);
        assertNotNull(id);
        assertEquals(IdType.AUTO, id.type());
    }

    @Test
    void createdAtIsFilledWhenInserted() throws NoSuchFieldException {
        assertEquals(FieldFill.INSERT, fillOf("createdAt"));
    }

    @Test
    void updatedAtIsFilledWhenInsertedAndUpdated() throws NoSuchFieldException {
        assertEquals(FieldFill.INSERT_UPDATE, fillOf("updatedAt"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void theRegisteredHandlerFillsAnEntityThatExtendsBaseEntity() {
        MetaObjectHandler handler = new MybatisPlusConfig(mock(ObjectProvider.class)).metaObjectHandler();
        Probe probe = new Probe();

        handler.insertFill(SystemMetaObject.forObject(probe));
        assertNotNull(probe.getCreatedAt());
        assertNotNull(probe.getUpdatedAt());

        LocalDateTime insertedAt = probe.getCreatedAt();
        handler.updateFill(SystemMetaObject.forObject(probe));
        assertEquals(insertedAt, probe.getCreatedAt(), "更新时不动创建时间");
        assertNotNull(probe.getUpdatedAt());
    }

    @Test
    @SuppressWarnings("unchecked")
    void theRegisteredHandlerStampsUpdatedAtOnUpdate() {
        // 只走更新这一步：插入时填过的更新时间会掩盖「更新时到底有没有再盖一次」，所以这里不先插入
        MetaObjectHandler handler = new MybatisPlusConfig(mock(ObjectProvider.class)).metaObjectHandler();
        Probe probe = new Probe();
        LocalDateTime insertedAt = LocalDateTime.of(2026, 1, 2, 3, 4);
        probe.setCreatedAt(insertedAt);

        handler.updateFill(SystemMetaObject.forObject(probe));
        assertNotNull(probe.getUpdatedAt(), "更新时要盖上更新时间");
        assertEquals(insertedAt, probe.getCreatedAt(), "更新时不动创建时间");
    }

    @Test
    @SuppressWarnings("unchecked")
    void theRegisteredHandlerLeavesFieldsWithoutFillAnnotationAlone() {
        MetaObjectHandler handler = new MybatisPlusConfig(mock(ObjectProvider.class)).metaObjectHandler();
        Plain plain = new Plain();

        handler.insertFill(SystemMetaObject.forObject(plain));
        handler.updateFill(SystemMetaObject.forObject(plain));
        assertNull(plain.getCreatedAt());
        assertNull(plain.getUpdatedAt());
    }

    private static Class<?> typeOf(String name) {
        try {
            return BaseEntity.class.getDeclaredField(name).getType();
        } catch (NoSuchFieldException e) {
            throw new AssertionError("BaseEntity 没有字段 " + name, e);
        }
    }

    private static FieldFill fillOf(String name) throws NoSuchFieldException {
        TableField field = BaseEntity.class.getDeclaredField(name).getAnnotation(TableField.class);
        assertNotNull(field, name + " 没有 @TableField");
        return field.fill();
    }
}
