package cn.com.css.system.mapper;

import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.com.css.common.annotation.DataScope;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class SysUserMapperDataScopeTest {

    @Test
    @DisplayName("用户分页查询声明了 sys_user 表的数据权限")
    void userPageShouldDeclareDataScope() throws NoSuchMethodException {
        Method method = SysUserMapper.class.getMethod("selectUserPage",
                IPage.class, String.class, Long.class, Integer.class, Long.class, String.class, boolean.class);

        DataScope dataScope = method.getAnnotation(DataScope.class);

        assertThat(dataScope).isNotNull();
        assertThat(dataScope.table()).isEqualTo("sys_user");
        assertThat(dataScope.deptColumn()).isEqualTo("dept_id");
        assertThat(dataScope.userColumn()).isEqualTo("id");
    }
}
