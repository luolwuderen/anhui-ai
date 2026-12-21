package cn.com.css.biz.controller;

import cn.com.css.biz.dto.KbCreateLibRequest;
import cn.com.css.biz.dto.KbSearchBatchRequest;
import cn.com.css.biz.dto.KbSearchBatchVO;
import cn.com.css.biz.dto.KbSearchCacheStatsVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.service.KbService;
import cn.com.css.system.audit.annotation.AuditLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.multipart.MultipartFile;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KbControllerTest {

    @Mock
    private KbService kbService;
    @InjectMocks
    private KbController controller;

    @Test
    @DisplayName("知识库、文档与检索接口返回服务结果")
    void shouldReturnLibsDocsAndSearch() {
        BizKbLib lib = new BizKbLib();
        lib.setName("专项债券政策法规库");
        when(kbService.libs()).thenReturn(List.of(lib));
        BizKbDoc doc = new BizKbDoc();
        doc.setDocName("管理办法.pdf");
        when(kbService.docs(any(), any(), any())).thenReturn(List.of(doc));
        KbSearchResultVO hit = new KbSearchResultVO();
        hit.setDocName("管理办法.pdf");
        when(kbService.search("覆盖倍数", 1L, 5)).thenReturn(List.of(hit));

        assertThat(controller.libs().getData()).hasSize(1);
        assertThat(controller.docs(1L, null, null).getData()).hasSize(1);
        assertThat(controller.search("覆盖倍数", 1L, 5).getData()).hasSize(1);
    }

    @Test
    @DisplayName("新建知识库透传创建请求")
    void shouldCreateLib() {
        KbCreateLibRequest request = new KbCreateLibRequest();
        request.setName("绩效评价库");
        request.setType("制度");
        BizKbLib lib = new BizKbLib();
        lib.setName("绩效评价库");
        when(kbService.createLib(request)).thenReturn(lib);

        assertThat(controller.createLib(request).getData().getName()).isEqualTo("绩效评价库");
    }

    @Test
    @DisplayName("批量检索、缓存统计与清理接口透传并配置权限与审计")
    void shouldExposeBatchAndCacheEndpoints() throws Exception {
        KbSearchBatchRequest request = new KbSearchBatchRequest();
        request.setQueries(List.of("覆盖倍数"));
        KbSearchBatchVO batch = new KbSearchBatchVO();
        batch.setTotal(1);
        when(kbService.searchBatch(request)).thenReturn(batch);
        KbSearchCacheStatsVO stats = new KbSearchCacheStatsVO();
        stats.setEnabled(true);
        when(kbService.cacheStats()).thenReturn(stats);
        when(kbService.clearCache()).thenReturn(2);

        assertThat(controller.searchBatch(request).getData().getTotal()).isEqualTo(1);
        assertThat(controller.cacheStats().getData().getEnabled()).isTrue();
        assertThat(controller.clearCache().getData()).isEqualTo(2);

        Method batchMethod = KbController.class.getMethod("searchBatch", KbSearchBatchRequest.class);
        assertThat(batchMethod.getAnnotation(PreAuthorize.class).value()).contains("kb:list");
        assertThat(batchMethod.getAnnotation(AuditLog.class)).isNull();

        Method statsMethod = KbController.class.getMethod("cacheStats");
        assertThat(statsMethod.getAnnotation(PreAuthorize.class).value()).contains("kb:list");
        assertThat(statsMethod.getAnnotation(AuditLog.class)).isNull();

        Method clearMethod = KbController.class.getMethod("clearCache");
        assertThat(clearMethod.getAnnotation(PreAuthorize.class).value()).contains("kb:index");
        assertThat(clearMethod.getAnnotation(AuditLog.class)).isNotNull();
    }

    @Test
    @DisplayName("上传、索引、删除接口配置权限点及审计日志")
    void shouldDeclarePermissionsAndAudit() throws Exception {
        Method upload = KbController.class.getMethod("upload", Long.class, MultipartFile.class);
        assertThat(upload.getAnnotation(PreAuthorize.class).value()).contains("kb:upload");
        assertThat(upload.getAnnotation(AuditLog.class)).isNotNull();

        Method index = KbController.class.getMethod("index", Long.class);
        assertThat(index.getAnnotation(PreAuthorize.class).value()).contains("kb:index");
        assertThat(index.getAnnotation(AuditLog.class)).isNotNull();

        Method delete = KbController.class.getMethod("delete", Long.class);
        assertThat(delete.getAnnotation(PreAuthorize.class).value()).contains("kb:delete");
        assertThat(delete.getAnnotation(AuditLog.class)).isNotNull();

        Method strategy = KbController.class.getMethod("sliceStrategy");
        assertThat(strategy.getAnnotation(PreAuthorize.class).value()).contains("kb:list");
        assertThat(strategy.getAnnotation(AuditLog.class)).isNull();

        Method preview = KbController.class.getMethod("preview",
                cn.com.css.biz.dto.SlicePreviewRequest.class);
        assertThat(preview.getAnnotation(PreAuthorize.class).value()).contains("kb:list");
        assertThat(preview.getAnnotation(AuditLog.class)).isNull();

        Method reindex = KbController.class.getMethod("reindex", Long.class);
        assertThat(reindex.getAnnotation(PreAuthorize.class).value()).contains("kb:index");
        assertThat(reindex.getAnnotation(AuditLog.class)).isNotNull();
    }
}
