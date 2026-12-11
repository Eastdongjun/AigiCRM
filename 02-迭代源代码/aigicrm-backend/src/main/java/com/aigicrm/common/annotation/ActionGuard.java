package com.aigicrm.common.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 动作守卫声明注解（ACTION-GUARD-COVERAGE-DELTA-20261212）：挂在 Controller 方法上，告诉 {@code ActionGuardAspect}
 * 这个接口算哪个动作。未声明时守卫按方法名前缀推（create / update / delete / export / import / upload …，兼容存量行为）。
 *
 * 用在名字不在那些前缀里的写接口上（改名、替换、回滚、指派、处理这类）。前缀是对全部控制器生效的，不加新的前缀；
 * 一个接口该算什么，在它自己身上说。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface ActionGuard {

    String CREATE = "create";
    String EDIT = "edit";
    String DELETE = "delete";
    String EXPORT = "export";
    String IMPORT = "import";
    String UPLOAD = "upload";

    /** 这个接口算哪个动作：create / edit / delete / export / import / upload（规则里 actions 的键） */
    String value();
}
