package cn.com.css.common.annotation;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 数据权限标记：标注在 Mapper 方法上，查询时自动追加当前用户数据范围条件。
 * 范围取值为 ALL / DEPT / DEPT_AND_CHILD / SELF，多个角色取并集，含 ALL 则不过滤。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface DataScope {

    /** 需要过滤的表名，与 SQL 中 from/join 的表名一致 */
    String table();

    /** 部门字段名（表内真实列名） */
    String deptColumn() default "dept_id";

    /** 用户字段名（SELF 范围按此列等于当前用户匹配） */
    String userColumn() default "id";
}
