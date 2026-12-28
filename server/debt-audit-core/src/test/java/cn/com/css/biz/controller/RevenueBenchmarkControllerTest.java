package cn.com.css.biz.controller;

import cn.com.css.biz.dto.RevenueBenchmarkSaveRequest;
import cn.com.css.biz.entity.BizRevenueBenchmark;
import cn.com.css.biz.service.RevenueBenchmarkService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RevenueBenchmarkControllerTest {

    @Mock
    private RevenueBenchmarkService benchmarkService;

    @InjectMocks
    private RevenueBenchmarkController controller;

    @Test
    @DisplayName("分页查询、保存和删除基准委托服务")
    void shouldDelegateBenchmarkOperations() {
        PageResult<BizRevenueBenchmark> page = PageResult.of(1, List.of(new BizRevenueBenchmark()));
        PageQuery query = new PageQuery();
        RevenueBenchmarkSaveRequest request = new RevenueBenchmarkSaveRequest();
        BizRevenueBenchmark saved = new BizRevenueBenchmark();
        when(benchmarkService.page(query, "TUITION", "ENABLED", "合肥")).thenReturn(page);
        when(benchmarkService.save(request)).thenReturn(saved);

        assertThat(controller.page(query, "TUITION", "ENABLED", "合肥").getData()).isSameAs(page);
        assertThat(controller.save(request).getData()).isSameAs(saved);

        controller.delete(31L);
        verify(benchmarkService).delete(31L);
    }

    @Test
    @DisplayName("查询和维护使用独立基准权限")
    void shouldDeclareAuthorities() throws NoSuchMethodException {
        PreAuthorize read = RevenueBenchmarkController.class
                .getMethod("page", PageQuery.class, String.class, String.class, String.class)
                .getAnnotation(PreAuthorize.class);
        PreAuthorize save = RevenueBenchmarkController.class
                .getMethod("save", RevenueBenchmarkSaveRequest.class)
                .getAnnotation(PreAuthorize.class);
        PreAuthorize delete = RevenueBenchmarkController.class
                .getMethod("delete", Long.class)
                .getAnnotation(PreAuthorize.class);

        assertThat(read.value()).isEqualTo("hasAuthority('benchmark:list')");
        assertThat(save.value()).isEqualTo("hasAuthority('benchmark:edit')");
        assertThat(delete.value()).isEqualTo("hasAuthority('benchmark:edit')");
    }
}
