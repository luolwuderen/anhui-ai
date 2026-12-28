package cn.com.css.biz.workflow.node;

import cn.com.css.biz.entity.BizKbChunk;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizProjectDeclare;
import cn.com.css.biz.mapper.BizKbChunkMapper;
import cn.com.css.biz.mapper.BizKbDocMapper;
import cn.com.css.biz.mapper.BizKbLibMapper;
import cn.com.css.biz.mapper.BizProjectDeclareMapper;
import com.baomidou.mybatisplus.core.conditions.Wrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CurrentIssueEvidenceResolverTest {

    @Mock
    private BizProjectDeclareMapper declareMapper;
    @Mock
    private BizKbLibMapper kbLibMapper;
    @Mock
    private BizKbDocMapper kbDocMapper;
    @Mock
    private BizKbChunkMapper kbChunkMapper;

    @InjectMocks
    private CurrentIssueEvidenceResolver resolver;

    @Test
    void shouldPreferBatchDeclareAmount() {
        BizProjectDeclare declare = new BizProjectDeclare();
        declare.setItemLabel("本批次发行金额");
        declare.setItemValue("7,300.00 万元");
        when(declareMapper.selectList(any(Wrapper.class))).thenReturn(List.of(declare));

        Map<String, Object> variables = resolver.resolve(18L);

        assertThat(variables.get("BATCH_ISSUE_AMOUNT@SUP")).isEqualTo("7300万元");
        assertThat(variables.get("BATCH_ISSUE_SOURCE@SUP").toString()).contains("本批次发行金额");
    }

    @Test
    void shouldParseSentenceFromSupplementChunk() {
        mockEmptyDeclare();
        mockKnowledgeBase("合肥至武汉高速铁路（六安段）发行情况补充说明.txt",
                "二、本次专项债券发行金额及年限 本次专项债发行15000万元，期限30年。");

        Map<String, Object> variables = resolver.resolve(17L);

        assertThat(variables.get("BATCH_ISSUE_AMOUNT@SUP")).isEqualTo("15000万元");
        assertThat(variables.get("BATCH_ISSUE_SOURCE@SUP").toString()).contains("发行情况补充说明");
    }

    @Test
    void shouldParseTableHeaderAmountWithoutTrailingUnit() {
        mockEmptyDeclare();
        mockKnowledgeBase("发行情况补充说明-贵池段.txt",
                "二、本次专项债券发行金额及期限 发行金额（万元） 15,000.00 发行期限（年） 30");

        Map<String, Object> variables = resolver.resolve(19L);

        assertThat(variables.get("BATCH_ISSUE_AMOUNT@SUP")).isEqualTo("15000万元");
    }

    private void mockEmptyDeclare() {
        when(declareMapper.selectList(any(Wrapper.class))).thenReturn(List.of());
        BizKbLib lib = new BizKbLib();
        lib.setId(17L);
        when(kbLibMapper.selectList(any(Wrapper.class))).thenReturn(List.of(lib));
    }

    private void mockKnowledgeBase(String docName, String content) {
        BizKbDoc doc = new BizKbDoc();
        doc.setId(36L);
        doc.setLibId(17L);
        doc.setDocName(docName);
        when(kbDocMapper.selectList(any(Wrapper.class))).thenReturn(List.of(doc));

        BizKbChunk chunk = new BizKbChunk();
        chunk.setDocId(36L);
        chunk.setChunkNo(6);
        chunk.setPageNo(1);
        chunk.setContent(content);
        when(kbChunkMapper.selectList(any(Wrapper.class))).thenReturn(List.of(chunk));
    }
}
