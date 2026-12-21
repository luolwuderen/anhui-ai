package cn.com.css.config;

import com.baomidou.mybatisplus.extension.plugins.handler.MultiDataPermissionHandler;
import cn.com.css.common.annotation.DataScope;
import cn.com.css.system.datascope.DataScopeFilter;
import cn.com.css.system.datascope.service.DataScopeService;
import net.sf.jsqlparser.JSQLParserException;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.schema.Table;
import org.springframework.beans.factory.ObjectProvider;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

/**
 * 数据权限处理器：仅对标注了 {@link DataScope} 的 Mapper 方法、且 SQL 中命中指定业务表的语句生效。
 */
public class DataScopeHandler implements MultiDataPermissionHandler {

    private static final String COUNT_METHOD_SUFFIX = "_mpCount";
    private static final Map<String, Optional<DataScope>> ANNOTATION_CACHE = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> RESOLVING = ThreadLocal.withInitial(() -> Boolean.FALSE);

    private final ObjectProvider<DataScopeService> dataScopeServiceProvider;

    public DataScopeHandler(ObjectProvider<DataScopeService> dataScopeServiceProvider) {
        this.dataScopeServiceProvider = dataScopeServiceProvider;
    }

    @Override
    public Expression getSqlSegment(Table table, Expression where, String mappedStatementId) {
        DataScope annotation = findAnnotation(mappedStatementId);
        if (annotation == null || !annotation.table().equalsIgnoreCase(table.getName())) {
            return null;
        }
        if (Boolean.TRUE.equals(RESOLVING.get())) {
            // 解析数据范围时的内部查询不再递归过滤
            return null;
        }
        DataScopeFilter filter;
        RESOLVING.set(Boolean.TRUE);
        try {
            filter = dataScopeServiceProvider.getObject().resolveCurrent();
        } finally {
            RESOLVING.remove();
        }
        if (filter == null || filter.unrestricted()) {
            return null;
        }
        String columnPrefix = table.getAlias() == null ? table.getName() : table.getAlias().getName();
        String condition = buildCondition(columnPrefix, annotation, filter);
        if (condition == null) {
            return null;
        }
        try {
            return CCJSqlParserUtil.parseCondExpression(condition);
        } catch (JSQLParserException e) {
            throw new IllegalStateException("数据权限条件解析失败: " + condition, e);
        }
    }

    private String buildCondition(String tablePrefix, DataScope annotation, DataScopeFilter filter) {
        String deptCondition = null;
        if (!filter.deptIds().isEmpty()) {
            String ids = filter.deptIds().stream().sorted().map(String::valueOf).collect(Collectors.joining(","));
            deptCondition = tablePrefix + "." + annotation.deptColumn() + " in (" + ids + ")";
        }
        String selfCondition = filter.selfUserId() == null ? null
                : tablePrefix + "." + annotation.userColumn() + " = " + filter.selfUserId();
        if (deptCondition == null) {
            return selfCondition;
        }
        return selfCondition == null ? deptCondition : "(" + deptCondition + " or " + selfCondition + ")";
    }

    private DataScope findAnnotation(String mappedStatementId) {
        if (mappedStatementId == null || mappedStatementId.isEmpty()) {
            return null;
        }
        return ANNOTATION_CACHE.computeIfAbsent(mappedStatementId, this::resolveAnnotation).orElse(null);
    }

    private Optional<DataScope> resolveAnnotation(String mappedStatementId) {
        String statementId = mappedStatementId.endsWith(COUNT_METHOD_SUFFIX)
                ? mappedStatementId.substring(0, mappedStatementId.length() - COUNT_METHOD_SUFFIX.length())
                : mappedStatementId;
        int separator = statementId.lastIndexOf('.');
        if (separator <= 0 || separator == statementId.length() - 1) {
            return Optional.empty();
        }
        String className = statementId.substring(0, separator);
        String methodName = statementId.substring(separator + 1);
        try {
            Class<?> mapperClass = Class.forName(className);
            for (Method method : mapperClass.getMethods()) {
                DataScope annotation = method.getAnnotation(DataScope.class);
                if (method.getName().equals(methodName) && annotation != null) {
                    return Optional.of(annotation);
                }
            }
        } catch (ClassNotFoundException ignored) {
            // 非 Mapper 接口的语句无需过滤
        }
        return Optional.empty();
    }
}
