package cn.com.css.config;

import cn.com.css.common.annotation.DataScope;
import cn.com.css.system.datascope.DataScopeFilter;
import cn.com.css.system.datascope.service.DataScopeService;
import net.sf.jsqlparser.expression.Alias;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.schema.Table;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DataScopeHandlerTest {

    @Mock
    private ObjectProvider<DataScopeService> dataScopeServiceProvider;
    @Mock
    private DataScopeService dataScopeService;

    private DataScopeHandler handler;

    @BeforeEach
    void setUp() {
        handler = new DataScopeHandler(dataScopeServiceProvider);
    }

    @Test
    @DisplayName("未标注 @DataScope 的语句不处理")
    void shouldIgnoreStatementWithoutAnnotation() {
        Expression result = handler.getSqlSegment(table("sys_user", "u"), null, statementId("selectPlain"));

        assertThat(result).isNull();
        verifyNoInteractions(dataScopeServiceProvider);
    }

    @Test
    @DisplayName("非注解指定表的关联表不追加条件")
    void shouldIgnoreJoinedTable() {
        Expression result = handler.getSqlSegment(table("sys_dept", "d"), null, statementId("selectUserPage"));

        assertThat(result).isNull();
        verifyNoInteractions(dataScopeServiceProvider);
    }

    @Test
    @DisplayName("ALL 范围不追加条件")
    void shouldNotAppendConditionWhenUnrestricted() {
        stubScope(DataScopeFilter.all());

        Expression result = handler.getSqlSegment(table("sys_user", "u"), null, statementId("selectUserPage"));

        assertThat(result).isNull();
    }

    @Test
    @DisplayName("DEPT 范围追加部门 in 条件，并按 id 升序去重拼接")
    void shouldAppendDeptCondition() {
        stubScope(new DataScopeFilter(false, Set.of(3L, 2L), null));

        Expression result = handler.getSqlSegment(table("sys_user", "u"), null, statementId("selectUserPage"));

        assertThat(normalize(result)).isEqualTo("U.DEPT_ID IN (2, 3)");
    }

    @Test
    @DisplayName("SELF 范围按用户列兜底")
    void shouldAppendSelfCondition() {
        stubScope(new DataScopeFilter(false, Set.of(), 4L));

        Expression result = handler.getSqlSegment(table("sys_user", "u"), null, statementId("selectUserPage"));

        assertThat(normalize(result)).isEqualTo("U.ID = 4");
    }

    @Test
    @DisplayName("部门与本人范围同时存在时用 or 连接")
    void shouldAppendDeptOrSelfCondition() {
        stubScope(new DataScopeFilter(false, Set.of(2L), 4L));

        Expression result = handler.getSqlSegment(table("sys_user", "u"), null, statementId("selectUserPage"));

        assertThat(normalize(result))
                .contains("U.DEPT_ID IN (2)")
                .contains("OR")
                .contains("U.ID = 4");
    }

    @Test
    @DisplayName("无表别名时使用表名限定列")
    void shouldUseTableNameWithoutAlias() {
        stubScope(new DataScopeFilter(false, Set.of(2L), null));

        Expression result = handler.getSqlSegment(table("sys_user", null), null, statementId("selectUserPage"));

        assertThat(normalize(result)).isEqualTo("SYS_USER.DEPT_ID IN (2)");
    }

    @Test
    @DisplayName("分页自动生成的 count 语句同样追加条件")
    void shouldApplyToPaginationCountStatement() {
        stubScope(new DataScopeFilter(false, Set.of(2L), null));

        Expression result = handler.getSqlSegment(table("sys_user", "u"), null,
                statementId("selectUserPage") + "_mpCount");

        assertThat(normalize(result)).isEqualTo("U.DEPT_ID IN (2)");
    }

    @Test
    @DisplayName("支持注解自定义表名与部门/用户列")
    void shouldUseCustomColumns() {
        stubScope(new DataScopeFilter(false, Set.of(7L), 9L));

        Expression result = handler.getSqlSegment(table("biz_project", null), null,
                statementId("selectProjectPage"));

        assertThat(normalize(result))
                .contains("BIZ_PROJECT.DEPT_CODE IN (7)")
                .contains("BIZ_PROJECT.CREATE_BY = 9");
    }

    @Test
    @DisplayName("解析数据范围过程中的嵌套查询不递归追加条件")
    void shouldSkipNestedStatementWhileResolving() {
        DataScopeHandler[] holder = new DataScopeHandler[1];
        when(dataScopeServiceProvider.getObject()).thenReturn(dataScopeService);
        when(dataScopeService.resolveCurrent()).thenAnswer(invocation -> {
            Expression nested = holder[0].getSqlSegment(table("sys_user", "u"), null, statementId("selectUserPage"));
            assertThat(nested).isNull();
            return new DataScopeFilter(false, Set.of(2L), null);
        });
        holder[0] = new DataScopeHandler(dataScopeServiceProvider);

        Expression result = holder[0].getSqlSegment(table("sys_user", "u"), null, statementId("selectUserPage"));

        assertThat(normalize(result)).isEqualTo("U.DEPT_ID IN (2)");
    }

    private void stubScope(DataScopeFilter filter) {
        when(dataScopeServiceProvider.getObject()).thenReturn(dataScopeService);
        when(dataScopeService.resolveCurrent()).thenReturn(filter);
    }

    private String statementId(String methodName) {
        return TestUserMapper.class.getName() + "." + methodName;
    }

    private Table table(String name, String alias) {
        Table table = new Table(name);
        if (alias != null) {
            table.setAlias(new Alias(alias));
        }
        return table;
    }

    private String normalize(Expression expression) {
        assertThat(expression).isNotNull();
        return expression.toString().replaceAll("\\s+", " ").trim().toUpperCase();
    }

    interface TestUserMapper {

        @DataScope(table = "sys_user")
        void selectUserPage();

        @DataScope(table = "biz_project", deptColumn = "dept_code", userColumn = "create_by")
        void selectProjectPage();

        void selectPlain();
    }
}
