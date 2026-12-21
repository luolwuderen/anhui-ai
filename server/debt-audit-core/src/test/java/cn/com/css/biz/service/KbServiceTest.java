package cn.com.css.biz.service;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import cn.com.css.biz.ai.component.EmbeddingClient;
import cn.com.css.biz.ai.component.VectorIndexClient;
import cn.com.css.biz.service.impl.KbServiceImpl;
import cn.com.css.biz.dto.KbCreateLibRequest;
import cn.com.css.biz.dto.KbSliceStrategyRequest;
import cn.com.css.biz.dto.KbReindexVO;
import cn.com.css.biz.dto.KbSearchBatchRequest;
import cn.com.css.biz.dto.KbSearchBatchVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.dto.SlicePreviewRequest;
import cn.com.css.biz.dto.SlicePreviewVO;
import cn.com.css.biz.dto.SliceStrategy;
import cn.com.css.biz.entity.BizKbChunk;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.mapper.BizKbChunkMapper;
import cn.com.css.biz.mapper.BizKbDocMapper;
import cn.com.css.biz.mapper.BizKbLibMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.common.exception.BizException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class KbServiceTest {

    @Mock
    private BizKbLibMapper libMapper;
    @Mock
    private BizKbDocMapper docMapper;
    @Mock
    private BizKbChunkMapper chunkMapper;
    @Mock
    private EmbeddingClient embeddingClient;
    @Mock
    private SliceStrategyService sliceStrategyService;
    @Mock
    private TransactionTemplate transactionTemplate;
    @Mock
    private KbSearchCacheService searchCacheService;
    @Mock
    private KbVisibilityService visibilityService;
    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private VectorIndexClient vectorIndexClient;

    private KbService service;

    @BeforeEach
    void setUp() {
        lenient().when(sliceStrategyService.current())
                .thenReturn(new SliceStrategy(500, 80, 40, 1200, true));
        lenient().when(searchCacheService.enabled()).thenReturn(false);
        lenient().when(visibilityService.isAdmin()).thenReturn(true);
        service = new KbServiceImpl(libMapper, docMapper, chunkMapper, embeddingClient, new ObjectMapper(),
                sliceStrategyService, new ChunkSplitter(), transactionTemplate, searchCacheService,
                visibilityService, projectMapper, vectorIndexClient);
    }

    @Test
    @DisplayName("上传文件写入待入库文档并累加库文件数")
    void shouldUploadDocument() {
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setFileCount(3);
        lib.setChunkCount(10);
        when(libMapper.selectById(1L)).thenReturn(lib);
        MockMultipartFile file = new MockMultipartFile("file", "专项债券管理办法.pdf", "application/pdf",
                "demo".getBytes(StandardCharsets.UTF_8));

        BizKbDoc doc = service.upload(1L, file, "张伟");

        assertThat(doc.getStatus()).isEqualTo(BizKbDoc.STATUS_PENDING);
        assertThat(doc.getFileType()).isEqualTo("PDF");
        assertThat(lib.getFileCount()).isEqualTo(4);
        verify(docMapper).insert(doc);
        verify(libMapper).updateById(lib);
    }

    @Test
    @DisplayName("未接入向量服务时重建索引仅生成关键词索引并标注")
    void shouldIndexDocument() {
        BizKbDoc doc = new BizKbDoc();
        doc.setId(5L);
        doc.setLibId(1L);
        doc.setDocName("项目收益测算指引.pdf");
        doc.setChunkCount(0);
        when(docMapper.selectById(5L)).thenReturn(doc);
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setChunkCount(20);
        when(libMapper.selectById(1L)).thenReturn(lib);

        BizKbDoc result = service.index(5L);

        assertThat(result.getStatus()).isEqualTo(BizKbDoc.STATUS_INDEXED);
        assertThat(result.getChunkCount()).isEqualTo(3);
        assertThat(result.getIndexTime()).isNotNull();
        assertThat(result.getIndexMethod()).isEqualTo(KbService.METHOD_KEYWORD);
        assertThat(result.getSliceSource()).isEqualTo(KbService.SOURCE_TEMPLATE);
        assertThat(result.getChunkSize()).isEqualTo(500);
        assertThat(result.getChunkOverlap()).isEqualTo(80);
        assertThat(lib.getChunkCount()).isEqualTo(23);
        ArgumentCaptor<BizKbChunk> captor = ArgumentCaptor.forClass(BizKbChunk.class);
        verify(chunkMapper, times(3)).insert(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(chunk -> {
            assertThat(chunk.getEmbedding()).isNull();
            assertThat(chunk.getChunkType()).isEqualTo(ChunkSplitter.TYPE_TEXT);
            assertThat(chunk.getCharCount()).isEqualTo(chunk.getContent().length());
        });
        verify(searchCacheService).invalidate(1L);
    }

    @Test
    @DisplayName("接入向量服务时重建索引写入片段向量并标注 VECTOR")
    void shouldIndexWithVector() {
        BizKbDoc doc = new BizKbDoc();
        doc.setId(6L);
        doc.setLibId(1L);
        doc.setDocName("地方政府专项债券资金管理办法.pdf");
        doc.setChunkCount(0);
        when(docMapper.selectById(6L)).thenReturn(doc);
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setChunkCount(0);
        when(libMapper.selectById(1L)).thenReturn(lib);
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.model()).thenReturn("bge-small-zh");
        when(embeddingClient.embed(anyList())).thenReturn(List.of(
                List.of(1.0, 0.0), List.of(0.0, 1.0), List.of(0.6, 0.8)));

        BizKbDoc result = service.index(6L);

        assertThat(result.getIndexMethod()).isEqualTo(KbService.METHOD_VECTOR);
        ArgumentCaptor<BizKbChunk> captor = ArgumentCaptor.forClass(BizKbChunk.class);
        verify(chunkMapper, times(3)).insert(captor.capture());
        assertThat(captor.getAllValues()).allSatisfy(chunk -> {
            assertThat(chunk.getEmbedding()).isNotBlank();
            assertThat(chunk.getEmbedModel()).isEqualTo("bge-small-zh");
        });
    }

    @Test
    @DisplayName("向量化失败时重索引降级关键词索引，不中断")
    void shouldFallbackWhenIndexEmbeddingFails() {
        BizKbDoc doc = new BizKbDoc();
        doc.setId(7L);
        doc.setLibId(1L);
        doc.setDocName("测算口径说明.docx");
        doc.setChunkCount(0);
        when(docMapper.selectById(7L)).thenReturn(doc);
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setChunkCount(0);
        when(libMapper.selectById(1L)).thenReturn(lib);
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.embed(anyList())).thenThrow(new IllegalStateException("HTTP 500"));

        BizKbDoc result = service.index(7L);

        assertThat(result.getStatus()).isEqualTo(BizKbDoc.STATUS_INDEXED);
        assertThat(result.getIndexMethod()).isEqualTo(KbService.METHOD_KEYWORD);
    }

    @Test
    @DisplayName("未接入向量服务时按关键词真实打分并标注 KEYWORD")
    void shouldSearchChunks() {
        BizKbChunk chunk = new BizKbChunk();
        chunk.setDocId(5L);
        chunk.setLibId(1L);
        chunk.setPageNo(7);
        chunk.setSection("四、覆盖倍数");
        chunk.setContent("项目本息覆盖倍数为 1.26，高于监管参考线 1.2。");
        when(chunkMapper.selectList(any(Wrapper.class))).thenReturn(List.of(chunk));
        BizKbDoc doc = new BizKbDoc();
        doc.setId(5L);
        doc.setLibId(1L);
        doc.setDocName("财务评估报告.pdf");
        when(docMapper.selectBatchIds(any())).thenReturn(List.of(doc));
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setName("财政评审标准库");
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(lib));

        List<KbSearchResultVO> results = service.search("覆盖倍数", 1L, 5);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getDocName()).isEqualTo("财务评估报告.pdf");
        assertThat(results.get(0).getLibName()).isEqualTo("财政评审标准库");
        assertThat(results.get(0).getPageNo()).isEqualTo(7);
        assertThat(results.get(0).getMethod()).isEqualTo(KbService.METHOD_KEYWORD);
        assertThat(results.get(0).getScore()).isGreaterThan(0.9);
        assertThat(results.get(0).getVectorScore()).isNull();
    }

    @Test
    @DisplayName("接入向量服务时按向量 0.7 + 关键词 0.3 融合排序")
    void shouldSearchHybrid() {
        BizKbChunk semantic = chunk(5L, 1L, "项目收益测算应当遵循谨慎性原则，收入单价不得明显偏高。");
        semantic.setEmbedding("[0.98,0.2]");
        BizKbChunk literal = chunk(6L, 1L, "覆盖倍数是本息覆盖倍数的简称，具体计算见附表。");
        literal.setEmbedding("[0.2,0.98]");
        when(chunkMapper.selectList(any(Wrapper.class))).thenReturn(List.of(semantic, literal));
        when(docMapper.selectBatchIds(any())).thenReturn(List.of(doc(5L, "编制指引.pdf"), doc(6L, "说明.docx")));
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setName("财政评审标准库");
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(lib));
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.embed(anyList())).thenReturn(List.of(List.of(1.0, 0.0)));

        List<KbSearchResultVO> results = service.search("覆盖倍数", 1L, 5);

        assertThat(results).hasSize(2);
        assertThat(results.get(0).getMethod()).isEqualTo(KbService.METHOD_HYBRID);
        assertThat(results.get(0).getVectorScore()).isNotNull();
        // 语义相近但字面不含查询词的片段排在字面命中之前（向量权重更高）
        assertThat(results.get(0).getContent()).contains("谨慎性");
        assertThat(results.get(0).getScore()).isGreaterThan(results.get(1).getScore());
    }

    @Test
    @DisplayName("查询向量化失败时降级关键词检索，不伪造向量分")
    void shouldFallbackToKeywordWhenQueryEmbeddingFails() {
        BizKbChunk chunk = chunk(5L, 1L, "项目本息覆盖倍数为 1.26。");
        when(chunkMapper.selectList(any(Wrapper.class))).thenReturn(List.of(chunk));
        when(docMapper.selectBatchIds(any())).thenReturn(List.of(doc(5L, "财务评估报告.pdf")));
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setName("财政评审标准库");
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(lib));
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.embed(anyList())).thenThrow(new IllegalStateException("HTTP 500"));

        List<KbSearchResultVO> results = service.search("覆盖倍数", 1L, 5);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getMethod()).isEqualTo(KbService.METHOD_KEYWORD);
        assertThat(results.get(0).getVectorScore()).isNull();
        assertThat(results.get(0).getScore()).isGreaterThan(0.9);
    }

    @Test
    @DisplayName("接入向量检索库时按召回结果回表融合打分，标注 HYBRID")
    void shouldSearchByVectorIndex() {
        BizKbChunk semantic = chunk(5L, 1L, "项目收益测算应当遵循谨慎性原则，收入单价不得明显偏高。");
        semantic.setId(51L);
        BizKbChunk literal = chunk(6L, 1L, "覆盖倍数是本息覆盖倍数的简称。");
        literal.setId(61L);
        when(chunkMapper.selectBatchIds(any())).thenReturn(List.of(semantic, literal));
        when(docMapper.selectBatchIds(any())).thenReturn(List.of(doc(5L, "编制指引.pdf"), doc(6L, "说明.docx")));
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setName("财政评审标准库");
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(lib));
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.embed(anyList())).thenReturn(List.of(List.of(1.0, 0.0)));
        when(vectorIndexClient.isConfigured()).thenReturn(true);
        when(vectorIndexClient.search(anyList(), anyList(), anyInt())).thenReturn(List.of(
                new VectorIndexClient.Hit(51L, 0.95), new VectorIndexClient.Hit(61L, 0.4)));

        List<KbSearchResultVO> results = service.search("覆盖倍数", 1L, 5);

        assertThat(results).hasSize(2);
        // 向量库召回结果直接回表，语义相近片段按融合分排在字面命中之前
        assertThat(results.get(0).getContent()).contains("谨慎性");
        assertThat(results.get(0).getVectorScore()).isEqualTo(0.95);
        assertThat(results.get(0).getMethod()).isEqualTo(KbService.METHOD_HYBRID);
        verify(chunkMapper, never()).selectList(any(Wrapper.class));
    }

    @Test
    @DisplayName("向量库召回失败时回落库表余弦，不伪造召回结果")
    void shouldFallbackWhenVectorIndexFails() {
        BizKbChunk chunk = chunk(5L, 1L, "项目本息覆盖倍数为 1.26。");
        chunk.setEmbedding("[1.0,0.0]");
        when(chunkMapper.selectList(any(Wrapper.class))).thenReturn(List.of(chunk));
        when(docMapper.selectBatchIds(any())).thenReturn(List.of(doc(5L, "财务评估报告.pdf")));
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setName("财政评审标准库");
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(lib));
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.embed(anyList())).thenReturn(List.of(List.of(1.0, 0.0)));
        when(vectorIndexClient.isConfigured()).thenReturn(true);
        when(vectorIndexClient.search(anyList(), anyList(), anyInt())).thenReturn(null);

        List<KbSearchResultVO> results = service.search("覆盖倍数", 1L, 5);

        assertThat(results).hasSize(1);
        assertThat(results.get(0).getVectorScore()).isEqualTo(1.0);
        assertThat(results.get(0).getMethod()).isEqualTo(KbService.METHOD_HYBRID);
    }

    @Test
    @DisplayName("项目检索：未绑定项目库时返回空库结果且不执行全局检索")
    void searchProjectReturnsEmptyWhenLibMissing() {
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of());

        KbService.ProjectSearchResult result = service.searchProject("实施方案", 15L, 5);

        assertThat(result.lib()).isNull();
        assertThat(result.results()).isEmpty();
        verify(visibilityService, never()).requireVisible(any());
    }

    @Test
    @DisplayName("项目检索：登录用户存在时校验项目库可见性，并限定该库检索")
    void searchProjectChecksVisibilityForUser() {
        BizKbLib projectLib = new BizKbLib();
        projectLib.setId(14L);
        projectLib.setName("合肥新桥S1线项目资料库");
        projectLib.setScope(KbVisibilityService.SCOPE_PROJECT);
        projectLib.setProjectId(15L);
        when(visibilityService.currentUserId()).thenReturn(1L);
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(projectLib));

        KbService.ProjectSearchResult result = service.searchProject("实施方案", 15L, 5);

        assertThat(result.lib()).isSameAs(projectLib);
        verify(visibilityService).requireVisible(projectLib);
    }

    @Test
    @DisplayName("项目检索：无登录态后台执行不做用户可见性校验，但仍按项目库 ID 限定范围")
    void searchProjectAllowsSystemExecutionScope() {
        BizKbLib projectLib = new BizKbLib();
        projectLib.setId(14L);
        projectLib.setName("合肥新桥S1线项目资料库");
        projectLib.setScope(KbVisibilityService.SCOPE_PROJECT);
        projectLib.setProjectId(15L);
        when(visibilityService.currentUserId()).thenReturn(null);
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(projectLib));

        KbService.ProjectSearchResult result = service.searchProject("实施方案", 15L, 5);

        assertThat(result.lib().getId()).isEqualTo(14L);
        verify(visibilityService, never()).requireVisible(any());
    }

    @Test
    @DisplayName("接入向量检索库时重建索引把片段向量写入向量库")
    void shouldPushVectorsToIndex() {
        BizKbDoc doc = new BizKbDoc();
        doc.setId(9L);
        doc.setLibId(1L);
        doc.setDocName("收益测算指引.pdf");
        doc.setChunkCount(0);
        when(docMapper.selectById(9L)).thenReturn(doc);
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setChunkCount(0);
        when(libMapper.selectById(1L)).thenReturn(lib);
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.model()).thenReturn("bge-small-zh");
        when(embeddingClient.embed(anyList())).thenReturn(List.of(
                List.of(1.0, 0.0), List.of(0.0, 1.0), List.of(0.6, 0.8)));
        long[] sequence = {100L};
        when(chunkMapper.insert(any(BizKbChunk.class))).thenAnswer(invocation -> {
            BizKbChunk chunk = invocation.getArgument(0);
            chunk.setId(++sequence[0]);
            return 1;
        });

        service.index(9L);

        ArgumentCaptor<List<VectorIndexClient.Point>> captor = ArgumentCaptor.forClass(List.class);
        verify(vectorIndexClient).replaceDoc(eq(9L), eq(1L), captor.capture());
        assertThat(captor.getValue()).hasSize(3);
        assertThat(captor.getValue().get(0).chunkId()).isEqualTo(101L);
        assertThat(captor.getValue().get(0).vector()).containsExactly(1.0, 0.0);
    }

    @Test
    @DisplayName("上传文本类文件时正文直接入库，供后续真实切片")
    void shouldStoreTextContentOnUpload() {
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setFileCount(0);
        lib.setChunkCount(0);
        when(libMapper.selectById(1L)).thenReturn(lib);
        MockMultipartFile file = new MockMultipartFile("file", "测算口径.txt", "text/plain",
                "项目收益应当覆盖债券本息。\n\n测算期应当与债券期限匹配。".getBytes(StandardCharsets.UTF_8));

        BizKbDoc doc = service.upload(1L, file, "张伟");

        assertThat(doc.getContentText()).contains("项目收益应当覆盖债券本息");
    }

    @Test
    @DisplayName("二进制类文件上传不写正文，仅保留元数据")
    void shouldNotStoreContentForBinaryUpload() {
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setFileCount(0);
        lib.setChunkCount(0);
        when(libMapper.selectById(1L)).thenReturn(lib);
        MockMultipartFile file = new MockMultipartFile("file", "实施方案.pdf", "application/pdf",
                "%PDF-1.4".getBytes(StandardCharsets.UTF_8));

        BizKbDoc doc = service.upload(1L, file, "张伟");

        assertThat(doc.getContentText()).isNull();
    }

    @Test
    @DisplayName("有正文时按切片策略切分：章节标注、长度上限与重叠，不编造页码")
    void shouldIndexRealTextContent() {
        BizKbDoc doc = new BizKbDoc();
        doc.setId(8L);
        doc.setLibId(1L);
        doc.setDocName("专项债券资金管理办法.txt");
        doc.setChunkCount(0);
        doc.setContentText("第一章 总则\n专项债券资金应当用于有一定收益的公益性项目，"
                + "不得用于经常性支出。".repeat(30) + "\n\n第二章 偿还\n"
                + "项目单位应当落实偿债资金来源，项目收益无法覆盖本息的由本级政府统筹安排。" + "不得通过债券置换。".repeat(20));
        when(docMapper.selectById(8L)).thenReturn(doc);
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setChunkCount(0);
        when(libMapper.selectById(1L)).thenReturn(lib);

        BizKbDoc result = service.index(8L);

        assertThat(result.getSliceSource()).isEqualTo(KbService.SOURCE_TEXT);
        assertThat(result.getChunkSize()).isEqualTo(500);
        assertThat(result.getChunkOverlap()).isEqualTo(80);
        ArgumentCaptor<BizKbChunk> captor = ArgumentCaptor.forClass(BizKbChunk.class);
        verify(chunkMapper, org.mockito.Mockito.atLeast(2)).insert(captor.capture());
        List<BizKbChunk> chunks = captor.getAllValues();
        assertThat(chunks).allSatisfy(chunk -> {
            assertThat(chunk.getContent()).isNotBlank();
            assertThat(chunk.getContent().length()).isLessThanOrEqualTo(500);
            assertThat(chunk.getPageNo()).isNull();
            assertThat(chunk.getEmbedding()).isNull();
            assertThat(chunk.getChunkType()).isEqualTo(ChunkSplitter.TYPE_TEXT);
            assertThat(chunk.getCharCount()).isEqualTo(chunk.getContent().length());
        });
        assertThat(chunks.get(0).getSection()).isEqualTo("第一章 总则");
        assertThat(chunks.get(0).getContent()).contains("专项债券资金应当用于");
        assertThat(chunks.get(chunks.size() - 1).getSection()).isEqualTo("第二章 偿还");
        assertThat(result.getChunkCount()).isEqualTo(chunks.size());
    }

    @Test
    @DisplayName("切片试算按文档正文返回章节、表格与长度统计，不落库")
    void shouldPreviewSlices() {
        BizKbDoc doc = new BizKbDoc();
        doc.setId(21L);
        doc.setDocName("测算口径.txt");
        doc.setContentText("一、测算范围\n项目收益应当覆盖债券本息。\n"
                + "| 项目 | 金额 |\n| 租金 | 3120 |\n| 服务费 | 480 |\n");
        when(docMapper.selectById(21L)).thenReturn(doc);
        when(sliceStrategyService.normalize(any(), any(), any(), any(), any()))
                .thenReturn(new SliceStrategy(300, 20, 40, 1200, true));

        SlicePreviewRequest request = new SlicePreviewRequest();
        request.setDocId(21L);
        request.setChunkSize(300);
        request.setOverlap(20);
        SlicePreviewVO vo = service.preview(request);

        assertThat(vo.getSource()).isEqualTo("DOC");
        assertThat(vo.getDocName()).isEqualTo("测算口径.txt");
        assertThat(vo.getChunkSize()).isEqualTo(300);
        assertThat(vo.getOverlap()).isEqualTo(20);
        assertThat(vo.getTotal()).isEqualTo(2);
        assertThat(vo.getTextCount()).isEqualTo(1);
        assertThat(vo.getTableCount()).isEqualTo(1);
        assertThat(vo.getItems()).hasSize(2);
        assertThat(vo.getItems().get(0).getSection()).isEqualTo("一、测算范围");
        assertThat(vo.getItems().get(1).getType()).isEqualTo(ChunkSplitter.TYPE_TABLE);
        assertThat(vo.getItems().get(1).getTypeName()).isEqualTo("表格");
        verify(chunkMapper, never()).insert(any(BizKbChunk.class));
    }

    @Test
    @DisplayName("切片试算缺少文档与正文时提示")
    void shouldRejectPreviewWithoutSource() {
        assertThatThrownBy(() -> service.preview(new SlicePreviewRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请选择有正文的文档或粘贴正文");
        BizKbDoc empty = new BizKbDoc();
        empty.setId(22L);
        empty.setDocName("扫描件.pdf");
        when(docMapper.selectById(22L)).thenReturn(empty);
        SlicePreviewRequest request = new SlicePreviewRequest();
        request.setDocId(22L);
        assertThatThrownBy(() -> service.preview(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("暂无正文");
    }

    @Test
    @DisplayName("按知识库批量重建逐文档执行，跳过无正文文档且失败不中断")
    void shouldReindexLibAndSkipOrFailIndividually() {
        BizKbLib lib = new BizKbLib();
        lib.setId(4L);
        lib.setName("案例库");
        lib.setChunkCount(0);
        when(libMapper.selectById(4L)).thenReturn(lib);

        BizKbDoc first = new BizKbDoc();
        first.setId(31L);
        first.setLibId(4L);
        first.setDocName("案例一.txt");
        first.setContentText("案例正文：项目收入测算应有区域对比依据。");
        BizKbDoc second = new BizKbDoc();
        second.setId(32L);
        second.setLibId(4L);
        second.setDocName("扫描件.pdf");
        second.setStatus(BizKbDoc.STATUS_PENDING);
        BizKbDoc third = new BizKbDoc();
        third.setId(33L);
        third.setLibId(4L);
        third.setDocName("案例二.txt");
        third.setContentText("案例正文二：覆盖倍数应审慎测算。");
        when(docMapper.selectList(any(Wrapper.class))).thenReturn(List.of(first, second, third));
        when(docMapper.selectById(31L)).thenReturn(first);
        when(docMapper.selectById(33L)).thenReturn(null);
        when(transactionTemplate.execute(any())).thenAnswer(invocation -> {
            TransactionCallback<?> callback = invocation.getArgument(0);
            return callback.doInTransaction(null);
        });

        KbReindexVO vo = service.reindexLib(4L);

        assertThat(vo.getLibName()).isEqualTo("案例库");
        assertThat(vo.getTotal()).isEqualTo(3);
        assertThat(vo.getSuccess()).isEqualTo(1);
        assertThat(vo.getFailed()).isEqualTo(1);
        assertThat(vo.getSkipped()).isEqualTo(1);
        assertThat(vo.getFailedDocs()).containsExactly("案例二.txt");
        assertThat(vo.getChunkCount()).isPositive();
        assertThat(first.getStatus()).isEqualTo(BizKbDoc.STATUS_INDEXED);
    }

    @Test
    @DisplayName("回填正文为空时提示，不写入")
    void shouldRejectBlankContent() {
        BizKbDoc doc = new BizKbDoc();
        doc.setId(9L);
        when(docMapper.selectById(9L)).thenReturn(doc);

        assertThatThrownBy(() -> service.saveContent(9L, "  "))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请提供文档正文内容");
    }

    @Test
    @DisplayName("解析产物回填时定位项目知识库并新建文档后重建索引")
    void shouldBackfillParseResultAsNewDoc() {
        BizKbLib lib = new BizKbLib();
        lib.setId(3L);
        lib.setName(KbService.PARSE_LIB_NAME);
        lib.setFileCount(2);
        lib.setChunkCount(10);
        when(libMapper.selectOne(any(Wrapper.class))).thenReturn(lib);
        when(libMapper.selectById(3L)).thenReturn(lib);
        when(docMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        BizKbDoc[] saved = new BizKbDoc[1];
        when(docMapper.insert(any(BizKbDoc.class))).thenAnswer(invocation -> {
            BizKbDoc doc = invocation.getArgument(0);
            doc.setId(100L);
            saved[0] = doc;
            return 1;
        });
        when(docMapper.selectById(100L)).thenAnswer(invocation -> saved[0]);

        BizKbDoc result = service.backfillFromParse("财务评估报告.pdf", 31,
                "项目本息覆盖倍数为 1.26。\n\n项目收益可以覆盖债券本息。", null);

        assertThat(saved[0].getSourceType()).isEqualTo(KbService.SOURCE_PARSE);
        assertThat(saved[0].getContentText()).contains("覆盖倍数");
        assertThat(saved[0].getFileType()).isEqualTo("PDF");
        assertThat(lib.getFileCount()).isEqualTo(3);
        assertThat(result.getStatus()).isEqualTo(BizKbDoc.STATUS_INDEXED);
        assertThat(result.getSliceSource()).isEqualTo(KbService.SOURCE_TEXT);
        assertThat(result.getChunkCount()).isEqualTo(1);
        assertThat(result.getPageCount()).isEqualTo(31);
        verify(chunkMapper).insert(any(BizKbChunk.class));
    }

    @Test
    @DisplayName("重复解析同一文件覆盖原文档正文，不新建重复文档")
    void shouldOverwriteExistingParseDoc() {
        BizKbLib lib = new BizKbLib();
        lib.setId(3L);
        lib.setName(KbService.PARSE_LIB_NAME);
        lib.setChunkCount(5);
        when(libMapper.selectOne(any(Wrapper.class))).thenReturn(lib);
        when(libMapper.selectById(3L)).thenReturn(lib);
        BizKbDoc existing = new BizKbDoc();
        existing.setId(77L);
        existing.setLibId(3L);
        existing.setDocName("财务评估报告.pdf");
        existing.setSourceType(KbService.SOURCE_PARSE);
        existing.setChunkCount(2);
        existing.setPageCount(31);
        when(docMapper.selectOne(any(Wrapper.class))).thenReturn(existing);
        when(docMapper.selectById(77L)).thenReturn(existing);

        BizKbDoc result = service.backfillFromParse("财务评估报告.pdf", 33, "更新后的正文：覆盖率 1.31。", null);

        verify(docMapper, never()).insert(any(BizKbDoc.class));
        assertThat(existing.getContentText()).isEqualTo("更新后的正文：覆盖率 1.31。");
        assertThat(existing.getPageCount()).isEqualTo(33);
        assertThat(result.getChunkCount()).isEqualTo(1);
        assertThat(lib.getChunkCount()).isEqualTo(4);
    }

    @Test
    @DisplayName("解析结果无正文或缺少文件名时跳过回填")
    void shouldSkipBackfillWhenContentMissing() {
        assertThatThrownBy(() -> service.backfillFromParse("财务评估报告.pdf", 31, "  ", null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("未包含正文");
        assertThatThrownBy(() -> service.backfillFromParse(" ", 31, "正文", null))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("缺少文件名称");
    }

    @Test
    @DisplayName("解析回填带项目归属时落该项目的项目级知识库")
    void shouldBackfillIntoProjectLib() {
        BizKbLib projectLib = new BizKbLib();
        projectLib.setId(12L);
        projectLib.setName("项目1");
        projectLib.setScope(KbVisibilityService.SCOPE_PROJECT);
        projectLib.setProjectId(9L);
        projectLib.setStatus("ENABLED");
        projectLib.setFileCount(0);
        projectLib.setChunkCount(0);
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(projectLib));
        when(libMapper.selectById(12L)).thenReturn(projectLib);
        when(docMapper.selectOne(any(Wrapper.class))).thenReturn(null);
        BizKbDoc[] saved = new BizKbDoc[1];
        when(docMapper.insert(any(BizKbDoc.class))).thenAnswer(invocation -> {
            BizKbDoc doc = invocation.getArgument(0);
            doc.setId(101L);
            saved[0] = doc;
            return 1;
        });
        when(docMapper.selectById(101L)).thenAnswer(invocation -> saved[0]);

        BizKbDoc result = service.backfillFromParse("实施方案.pdf", 12, "项目总投资 1.2 亿元。", 9L);

        assertThat(saved[0].getLibId()).isEqualTo(12L);
        assertThat(result.getLibId()).isEqualTo(12L);
        assertThat(projectLib.getFileCount()).isEqualTo(1);
        verify(libMapper, never()).selectOne(any(Wrapper.class));
    }

    @Test
    @DisplayName("项目级知识库按 project_id 定位，可见时返回该库")
    void shouldLocateVisibleProjectLib() {
        BizKbLib projectLib = new BizKbLib();
        projectLib.setId(12L);
        projectLib.setName("项目1");
        projectLib.setScope(KbVisibilityService.SCOPE_PROJECT);
        projectLib.setProjectId(9L);
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(projectLib));
        when(visibilityService.canSee(projectLib)).thenReturn(true);

        assertThat(service.visibleProjectLib(9L)).isSameAs(projectLib);
    }

    @Test
    @DisplayName("项目级知识库不可见或 projectId 为空时返回空，由调用方回落全库")
    void shouldReturnNullWhenProjectLibInvisible() {
        BizKbLib projectLib = new BizKbLib();
        projectLib.setId(12L);
        projectLib.setScope(KbVisibilityService.SCOPE_PROJECT);
        projectLib.setProjectId(9L);
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(projectLib));
        when(visibilityService.canSee(projectLib)).thenReturn(false);

        assertThat(service.visibleProjectLib(9L)).isNull();
        assertThat(service.visibleProjectLib(null)).isNull();
    }

    @Test
    @DisplayName("检索命中 L1 缓存时直接复用，不再扫描片段")
    void shouldReuseCacheHit() {
        when(searchCacheService.enabled()).thenReturn(true);
        when(searchCacheService.key("覆盖倍数", 1L, 5, null, "LIB:1")).thenReturn("cache-key");
        KbSearchResultVO hit = new KbSearchResultVO();
        hit.setContent("缓存片段");
        hit.setScore(0.9);
        when(searchCacheService.get("cache-key"))
                .thenReturn(new KbSearchCacheService.CachedSearch(List.of(hit), "L1"));

        List<KbSearchResultVO> results = service.search(" 覆盖倍数 ", 1L, 5);

        assertThat(results).containsExactly(hit);
        verify(chunkMapper, never()).selectList(any(Wrapper.class));
        verify(searchCacheService, never()).put(any(), any(), any(), anyInt(), any(), any(), anyList());
    }

    @Test
    @DisplayName("检索未命中时计算并写入两级缓存")
    void shouldStoreCacheOnMiss() {
        when(searchCacheService.enabled()).thenReturn(true);
        when(searchCacheService.key("覆盖倍数", 1L, 5, null, "LIB:1")).thenReturn("cache-key");
        when(searchCacheService.get("cache-key")).thenReturn(null);
        BizKbChunk chunk = chunk(5L, 1L, "项目本息覆盖倍数为 1.26。");
        when(chunkMapper.selectList(any(Wrapper.class))).thenReturn(List.of(chunk));
        when(docMapper.selectBatchIds(any())).thenReturn(List.of(doc(5L, "财务评估报告.pdf")));
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setName("财政评审标准库");
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(lib));

        List<KbSearchResultVO> results = service.search("覆盖倍数", 1L, 5);

        assertThat(results).hasSize(1);
        verify(searchCacheService).put(eq("cache-key"), eq("覆盖倍数"), eq(1L), eq(5),
                eq(KbService.METHOD_KEYWORD), isNull(), anyList());
    }

    @Test
    @DisplayName("批量检索去重合并重复查询，并一次完成查询向量化")
    void shouldBatchSearchWithDedupAndMergedEmbedding() {
        BizKbChunk chunk = chunk(5L, 1L, "项目本息覆盖倍数为 1.26，资金用途应当合规。");
        when(chunkMapper.selectList(any(Wrapper.class))).thenReturn(List.of(chunk));
        when(docMapper.selectBatchIds(any())).thenReturn(List.of(doc(5L, "财务评估报告.pdf")));
        BizKbLib lib = new BizKbLib();
        lib.setId(1L);
        lib.setName("财政评审标准库");
        when(libMapper.selectList(any(Wrapper.class))).thenReturn(List.of(lib));
        when(embeddingClient.isConfigured()).thenReturn(true);
        when(embeddingClient.model()).thenReturn("bge-small-zh");
        when(embeddingClient.embed(anyList())).thenReturn(List.of(List.of(1.0, 0.0), List.of(0.0, 1.0)));

        KbSearchBatchRequest request = new KbSearchBatchRequest();
        request.setQueries(List.of("覆盖倍数", " 覆盖倍数 ", "资金用途"));
        request.setLibId(1L);
        request.setTopK(5);
        KbSearchBatchVO vo = service.searchBatch(request);

        assertThat(vo.getTotal()).isEqualTo(3);
        assertThat(vo.getUnique()).isEqualTo(2);
        assertThat(vo.getComputed()).isEqualTo(2);
        assertThat(vo.getCacheHits()).isZero();
        assertThat(vo.getItems().get(0).getSource()).isEqualTo(KbService.SOURCE_COMPUTED);
        assertThat(vo.getItems().get(1).getReused()).isTrue();
        assertThat(vo.getItems().get(1).getSource()).isEqualTo(KbService.SOURCE_REUSED);
        assertThat(vo.getItems().get(2).getSource()).isEqualTo(KbService.SOURCE_COMPUTED);
        ArgumentCaptor<List<String>> texts = ArgumentCaptor.forClass(List.class);
        verify(embeddingClient, times(1)).embed(texts.capture());
        assertThat(texts.getValue()).containsExactly("覆盖倍数", "资金用途");
    }

    @Test
    @DisplayName("批量检索拒绝空查询与超量查询")
    void shouldRejectInvalidBatchRequest() {
        KbSearchBatchRequest empty = new KbSearchBatchRequest();
        empty.setQueries(List.of(" ", ""));
        assertThatThrownBy(() -> service.searchBatch(empty))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请输入检索内容");

        KbSearchBatchRequest tooMany = new KbSearchBatchRequest();
        tooMany.setQueries(java.util.stream.IntStream.range(0, 21)
                .mapToObj(index -> "问题" + index).toList());
        assertThatThrownBy(() -> service.searchBatch(tooMany))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("最多 20 条");
    }

    private BizKbChunk chunk(Long docId, Long libId, String content) {
        BizKbChunk chunk = new BizKbChunk();
        chunk.setDocId(docId);
        chunk.setLibId(libId);
        chunk.setPageNo(1);
        chunk.setSection("一、总则");
        chunk.setContent(content);
        return chunk;
    }

    private BizKbDoc doc(Long id, String name) {
        BizKbDoc doc = new BizKbDoc();
        doc.setId(id);
        doc.setLibId(1L);
        doc.setDocName(name);
        return doc;
    }

    @Test
    @DisplayName("空检索词直接提示")
    void shouldRejectBlankQuery() {
        assertThatThrownBy(() -> service.search(" ", null, 5))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请输入检索内容");
    }

    @Test
    @DisplayName("新建知识库保存上级、区划与切片策略")
    void shouldCreateLibWithParentRegionAndStrategy() {
        KbCreateLibRequest request = new KbCreateLibRequest();
        request.setName("专项债券绩效评价库");
        request.setType("制度");
        request.setParentId(0L);
        request.setRegionCodes(" 江苏省, 南京市 ,江苏省 ");
        request.setSliceStrategy("paragraph");
        when(libMapper.selectCount(any())).thenReturn(0L);

        BizKbLib created = service.createLib(request);

        ArgumentCaptor<BizKbLib> captor = ArgumentCaptor.forClass(BizKbLib.class);
        verify(libMapper).insert(captor.capture());
        BizKbLib saved = captor.getValue();
        assertThat(created.getParentId()).isEqualTo(0L);
        assertThat(saved.getRegionCodes()).isEqualTo("江苏省,南京市");
        assertThat(saved.getSliceStrategy()).isEqualTo("PARAGRAPH");
        assertThat(saved.getScope()).isEqualTo("GLOBAL");
    }

    @Test
    @DisplayName("上级知识库不存在时拒绝创建")
    void shouldRejectMissingParentLib() {
        KbCreateLibRequest request = new KbCreateLibRequest();
        request.setName("子库");
        request.setType("制度");
        request.setParentId(9L);
        when(libMapper.selectCount(any())).thenReturn(0L);
        when(libMapper.selectById(9L)).thenReturn(null);

        assertThatThrownBy(() -> service.createLib(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("上级知识库不存在");
    }

    @Test
    @DisplayName("手工新建项目库时忽略外部父节点，统一挂到项目知识库分组")
    void shouldForceProjectLibUnderProjectRootOnCreate() {
        KbCreateLibRequest request = new KbCreateLibRequest();
        request.setName("新桥机场项目库");
        request.setType("项目");
        request.setScope("PROJECT");
        request.setProjectId(15L);
        request.setParentId(999L);
        when(libMapper.selectCount(any())).thenReturn(0L);
        BizProject project = new BizProject();
        project.setId(15L);
        when(projectMapper.selectById(15L)).thenReturn(project);
        BizKbLib root = new BizKbLib();
        root.setId(3L);
        root.setName("项目知识库");
        when(libMapper.selectOne(any(Wrapper.class))).thenReturn(root);

        BizKbLib created = service.createLib(request);

        ArgumentCaptor<BizKbLib> captor = ArgumentCaptor.forClass(BizKbLib.class);
        verify(libMapper).insert(captor.capture());
        assertThat(created.getParentId()).isEqualTo(3L);
        assertThat(captor.getValue().getParentId()).isEqualTo(3L);
        assertThat(captor.getValue().getScope()).isEqualTo("PROJECT");
        assertThat(captor.getValue().getProjectId()).isEqualTo(15L);
        verify(libMapper, never()).selectById(999L);
    }

    @Test
    @DisplayName("自动准备项目知识库时挂到项目知识库分组")
    void shouldForceProjectLibUnderProjectRootOnEnsure() {
        BizProject project = new BizProject();
        project.setId(15L);
        project.setProjectName("新桥机场S1线");
        when(projectMapper.selectById(15L)).thenReturn(project);
        when(libMapper.selectCount(any())).thenReturn(0L);
        BizKbLib root = new BizKbLib();
        root.setId(3L);
        root.setName("项目知识库");
        when(libMapper.selectOne(any(Wrapper.class))).thenReturn(root);

        KbService.ProjectLibResult result = service.ensureProjectLib(15L, null);

        assertThat(result.created()).isTrue();
        ArgumentCaptor<BizKbLib> captor = ArgumentCaptor.forClass(BizKbLib.class);
        verify(libMapper).insert(captor.capture());
        assertThat(captor.getValue().getParentId()).isEqualTo(3L);
        assertThat(captor.getValue().getScope()).isEqualTo("PROJECT");
        assertThat(captor.getValue().getProjectId()).isEqualTo(15L);
    }

    @Test
    @DisplayName("非法切片策略被拒绝")
    void shouldRejectUnknownSliceStrategy() {
        KbCreateLibRequest request = new KbCreateLibRequest();
        request.setName("策略库");
        request.setType("制度");
        request.setSliceStrategy("RANDOM");
        when(libMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service.createLib(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("切片策略");
    }

    @Test
    @DisplayName("自定义切片保存归一后的参数")
    void shouldSaveCustomSliceConfig() {
        KbCreateLibRequest request = new KbCreateLibRequest();
        request.setName("自定义切片库");
        request.setType("制度");
        request.setSliceStrategy("custom");
        request.setSliceConfig("{\"chunkSize\":400,\"overlap\":20,\"headingDetect\":false}");
        when(libMapper.selectCount(any())).thenReturn(0L);

        service.createLib(request);

        ArgumentCaptor<BizKbLib> captor = ArgumentCaptor.forClass(BizKbLib.class);
        verify(libMapper).insert(captor.capture());
        BizKbLib saved = captor.getValue();
        assertThat(saved.getSliceStrategy()).isEqualTo("CUSTOM");
        assertThat(saved.getSliceConfig()).contains("\"chunkSize\":400")
                .contains("\"overlap\":20")
                .contains("\"headingDetect\":false");
    }

    @Test
    @DisplayName("自定义切片缺少参数时拒绝创建")
    void shouldRejectCustomSliceWithoutConfig() {
        KbCreateLibRequest request = new KbCreateLibRequest();
        request.setName("空配置库");
        request.setType("制度");
        request.setSliceStrategy("CUSTOM");
        when(libMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service.createLib(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("自定义切片需填写切片参数");
    }

    @Test
    @DisplayName("自定义切片重叠超限时拒绝创建")
    void shouldRejectCustomSliceOverlapTooLarge() {
        KbCreateLibRequest request = new KbCreateLibRequest();
        request.setName("超限库");
        request.setType("制度");
        request.setSliceStrategy("CUSTOM");
        request.setSliceConfig("{\"chunkSize\":200,\"overlap\":200}");
        when(libMapper.selectCount(any())).thenReturn(0L);

        assertThatThrownBy(() -> service.createLib(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("重叠字符");
    }

    @Test
    @DisplayName("修改已有知识库的切片策略并保存自定义参数")
    void shouldUpdateLibSliceStrategy() {
        BizKbLib lib = new BizKbLib();
        lib.setId(7L);
        when(libMapper.selectById(7L)).thenReturn(lib);
        KbSliceStrategyRequest request = new KbSliceStrategyRequest();
        request.setSliceStrategy("custom");
        request.setSliceConfig("{\"chunkSize\":600,\"overlap\":60,\"headingDetect\":true}");

        BizKbLib updated = service.updateSliceStrategy(7L, request);

        assertThat(updated.getSliceStrategy()).isEqualTo("CUSTOM");
        assertThat(updated.getSliceConfig()).contains("\"chunkSize\":600").contains("\"overlap\":60");
        verify(libMapper).updateSliceStrategy(eq(7L), eq("CUSTOM"),
                eq("{\"chunkSize\":600,\"overlap\":60,\"headingDetect\":true}"));
    }

    @Test
    @DisplayName("知识库不存在时拒绝修改切片策略")
    void shouldRejectUpdateSliceStrategyForMissingLib() {
        when(libMapper.selectById(8L)).thenReturn(null);

        assertThatThrownBy(() -> service.updateSliceStrategy(8L, new KbSliceStrategyRequest()))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("知识库不存在");
    }
}
