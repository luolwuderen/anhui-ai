package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.entity.BizProjectFile;
import cn.com.css.biz.mapper.BizParseTaskMapper;
import cn.com.css.biz.mapper.BizProjectFileMapper;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MaterialEvidenceResolverTest {

    @Mock
    private BizParseTaskMapper parseTaskMapper;

    @Mock
    private BizProjectFileMapper projectFileMapper;

    private MaterialEvidenceResolver resolver;

    @BeforeEach
    void setUp() {
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, BizParseTask.class);
        TableInfoHelper.initTableInfo(assistant, BizProjectFile.class);
        resolver = new MaterialEvidenceResolver(parseTaskMapper, projectFileMapper, new ObjectMapper());
        when(projectFileMapper.selectList(any())).thenReturn(List.of());
    }

    @Test
    @DisplayName("真实解析结果完整时汇总格式、首页关键字、首页印章和正文变量")
    void resolvesCompleteImplementationEvidence() {
        BizParseTask task = new BizParseTask();
        task.setFileName("实施方案.pdf");
        task.setDocType("IMPLEMENT_PLAN");
        task.setStatus(BizParseTask.STATUS_SUCCESS);
        task.setParseMethod(BizParseTask.METHOD_REAL);
        task.setResultJson("""
                {
                  "text": "某某项目实施方案\\n建设内容……",
                  "blocks": [{"page": 1, "text": "某某项目实施方案"}],
                  "seals": [{"page": 1, "unitName": "管委会公章"}],
                  "sealStatus": "CONFIGURED"
                }
                """);
        when(parseTaskMapper.selectList(any())).thenReturn(List.of(task));

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("MAT_PRESENT@SFA", 1)
                .containsEntry("MAT_FORMAT_OK@SFA", 1)
                .containsEntry("MAT_NAME_OK@SFA", 1)
                .containsEntry("MAT_FIRST_KEYWORD_OK@SFA", 1)
                .containsEntry("MAT_FIRST_SEAL_COUNT@SFA", 1)
                .containsEntry("MAT_DUPLICATE_OK@SFA", 1);
        assertThat(vars.get("MAT_DETAIL@SFA").toString()).contains("首页印章 1 枚");
    }

    @Test
    @DisplayName("仅有本地兜底记录时不下发首页关键字和印章变量，避免伪造解析证据")
    void omitsEvidenceVariablesForLocalFallback() {
        BizParseTask task = new BizParseTask();
        task.setFileName("法律意见书.docx");
        task.setDocType("LEGAL_OPINION");
        task.setStatus(BizParseTask.STATUS_SUCCESS);
        task.setParseMethod(BizParseTask.METHOD_LOCAL);
        when(parseTaskMapper.selectList(any())).thenReturn(List.of(task));

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("MAT_FORMAT_OK@LGL", 1)
                .containsEntry("MAT_NAME_OK@LGL", 1)
                .doesNotContainKey("MAT_FIRST_KEYWORD_OK@LGL")
                .doesNotContainKey("MAT_FIRST_SEAL_COUNT@LGL")
                .doesNotContainKey("MAT_TEXT_LENGTH@LGL");
        assertThat(vars.get("MAT_DETAIL@LGL").toString()).contains("缺少真实解析结果");
    }

    @Test
    @DisplayName("批复材料按文件名识别并校验全文印章")
    void resolvesApprovalAcrossAllPages() {
        BizParseTask task = new BizParseTask();
        task.setFileName("立项批复文件.pdf");
        task.setStatus(BizParseTask.STATUS_SUCCESS);
        task.setParseMethod(BizParseTask.METHOD_REAL);
        task.setResultJson("""
                {
                  "text": "关于项目可行性研究报告的批复",
                  "blocks": [{"page": 1, "text": "关于项目可行性研究报告的批复"}],
                  "seals": [{"page": 3, "unitName": "发改委公章"}],
                  "sealStatus": "CONFIGURED"
                }
                """);
        when(parseTaskMapper.selectList(any())).thenReturn(List.of(task));

        Map<String, Object> vars = resolver.resolve(15L);

        assertThat(vars).containsEntry("MAT_PRESENT@APR", 1)
                .containsEntry("MAT_FIRST_KEYWORD_OK@APR", 1)
                .containsEntry("MAT_SEAL_COUNT@APR", 1);
    }
}
