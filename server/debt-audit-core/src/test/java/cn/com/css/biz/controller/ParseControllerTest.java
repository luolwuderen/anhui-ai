package cn.com.css.biz.controller;

import cn.com.css.biz.dto.ParseCreateRequest;
import cn.com.css.biz.dto.ParseStatsVO;
import cn.com.css.biz.entity.BizParseLog;
import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.service.ParseService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.system.audit.annotation.AuditLog;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.prepost.PreAuthorize;

import java.lang.reflect.Method;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ParseControllerTest {

    @Mock
    private ParseService parseService;
    @InjectMocks
    private ParseController controller;

    @Test
    @DisplayName("解析任务分页与概览接口透传参数")
    void shouldReturnTaskPageAndStats() {
        when(parseService.page(any(PageQuery.class), any(), any(), any())).thenReturn(PageResult.of(0, List.of()));
        when(parseService.stats()).thenReturn(new ParseStatsVO());

        assertThat(controller.tasks(new PageQuery(), "实施方案", "SUCCESS", "OCR").getData().getTotal()).isZero();
        assertThat(controller.stats().getData()).isNotNull();
    }

    @Test
    @DisplayName("解析日志与执行接口返回服务结果")
    void shouldReturnLogsAndExecute() {
        BizParseLog log = new BizParseLog();
        log.setContent("开始解析");
        when(parseService.logs(3L)).thenReturn(List.of(log));
        BizParseTask task = new BizParseTask();
        task.setId(3L);
        task.setStatus(BizParseTask.STATUS_SUCCESS);
        when(parseService.execute(3L)).thenReturn(task);

        assertThat(controller.logs(3L).getData()).singleElement()
                .satisfies(item -> assertThat(item.getContent()).isEqualTo("开始解析"));
        assertThat(controller.execute(3L).getData().getStatus()).isEqualTo(BizParseTask.STATUS_SUCCESS);
    }

    @Test
    @DisplayName("提交解析与执行解析配置权限点及审计日志")
    void shouldDeclarePermissionsAndAudit() throws Exception {
        Method create = ParseController.class.getMethod("create", ParseCreateRequest.class);
        assertThat(create.getAnnotation(PreAuthorize.class).value()).contains("parse:create");
        assertThat(create.getAnnotation(AuditLog.class)).isNotNull();

        Method execute = ParseController.class.getMethod("execute", Long.class);
        assertThat(execute.getAnnotation(PreAuthorize.class).value()).contains("parse:execute");
        assertThat(execute.getAnnotation(AuditLog.class)).isNotNull();
    }
}
