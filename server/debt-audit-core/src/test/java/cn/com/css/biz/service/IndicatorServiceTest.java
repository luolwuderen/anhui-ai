package cn.com.css.biz.service;

import cn.com.css.biz.dto.IndicatorImportPreviewVO;
import cn.com.css.biz.dto.IndicatorMoveRequest;
import cn.com.css.biz.dto.IndicatorSaveRequest;
import cn.com.css.biz.dto.IndicatorTestRequest;
import cn.com.css.biz.dto.IndicatorTestResultVO;
import cn.com.css.biz.dto.IndicatorTreeVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorSynonym;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizIndicatorSynonymMapper;
import cn.com.css.biz.mapper.BizIndicatorSynonymWordMapper;
import cn.com.css.biz.service.impl.IndicatorServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class IndicatorServiceTest {

    @Mock
    private BizIndicatorMapper indicatorMapper;
    @Mock
    private BizIndicatorSynonymMapper synonymMapper;
    @Mock
    private BizIndicatorSynonymWordMapper synonymWordMapper;
    @Mock
    private IndicatorExtractService extractService;
    @Mock
    private SysDictItemMapper dictItemMapper;

    private IndicatorService service;
    private final IndicatorTrialFileParser trialFileParser = new IndicatorTrialFileParser();

    @BeforeEach
    void setUp() {
        service = new IndicatorServiceImpl(
                indicatorMapper, synonymMapper, synonymWordMapper, extractService,
                trialFileParser, dictItemMapper);
    }

    @Test
    @DisplayName("指标树按分类过滤并统计启用停用草稿数量")
    void shouldBuildTreeWithStats() {
        BizIndicator impl = category(1L, "IMPL", "实施方案指标");
        // 分类说明含「项目」，不应触发整组命中
        impl.setRemark("从项目实施方案中提取的要素指标");
        BizIndicator fin = category(2L, "FIN", "财评报告指标");
        when(indicatorMapper.selectList(any())).thenReturn(List.of(
                impl,
                fin,
                item(11L, 1L, "IMPL-A01", "项目名称", "ENABLED"),
                item(12L, 1L, "IMPL-A04", "项目总投资", "DRAFT"),
                item(13L, 1L, "IMPL-A05", "项目单位名称", "ENABLED"),
                item(21L, 2L, "FIN-B10", "本息覆盖倍数", "DISABLED")
        ));

        IndicatorTreeVO all = service.tree(null, null);
        assertThat(all.getGroups()).hasSize(2);
        assertThat(all.getTotal()).isEqualTo(4);
        assertThat(all.getEnabled()).isEqualTo(2);
        assertThat(all.getDisabled()).isEqualTo(1);
        assertThat(all.getDraft()).isEqualTo(1);

        // 连续包含匹配：搜索「项目名称」只命中同名指标，不误命中「项目单位名称」
        IndicatorTreeVO byName = service.tree(null, "项目名称");
        assertThat(byName.getHit()).isEqualTo(1);
        assertThat(byName.getGroups().get(0).getItems().get(0).getName()).isEqualTo("项目名称");

        // 分类说明含「项目」时也不整组命中，只返回名称包含「项目」的指标
        IndicatorTreeVO byProject = service.tree(null, "项目");
        assertThat(byProject.getGroups()).hasSize(1);
        assertThat(byProject.getHit()).isEqualTo(3);
        assertThat(byProject.getGroups().get(0).getItems())
                .extracting(BizIndicator::getName)
                .doesNotContain("本息覆盖倍数");

        IndicatorTreeVO filtered = service.tree("IMPL", "项目总");
        assertThat(filtered.getGroups()).hasSize(1);
        assertThat(filtered.getHit()).isEqualTo(1);
        assertThat(filtered.getGroups().get(0).getItems().get(0).getName()).isEqualTo("项目总投资");

        // 关键字只匹配二级指标名称，搜索一级分类名称不返回指标
        IndicatorTreeVO byCategoryKeyword = service.tree(null, "实施方案");
        assertThat(byCategoryKeyword.getGroups()).isEmpty();
        assertThat(byCategoryKeyword.getHit()).isZero();

        // 按分类筛选时仍返回该分类下全部二级指标
        IndicatorTreeVO byCategoryFilter = service.tree("IMPL", null);
        assertThat(byCategoryFilter.getGroups()).hasSize(1);
        assertThat(byCategoryFilter.getHit()).isEqualTo(3);

        // 编码不参与关键字搜索
        IndicatorTreeVO byCode = service.tree(null, "IMPL-A01");
        assertThat(byCode.getGroups()).isEmpty();
    }

    @Test
    @DisplayName("新增二级指标自动编码并继承分类材料名称")
    void shouldCreateIndicatorWithNextCode() {
        when(indicatorMapper.selectById(1L)).thenReturn(category(1L, "IMPL", "实施方案指标"));
        when(indicatorMapper.selectCount(any())).thenReturn(0L);
        when(indicatorMapper.selectList(any())).thenReturn(List.of(
                item(11L, 1L, "IMPL-A01", "项目名称", "ENABLED"),
                item(12L, 1L, "IMPL-A02", "业主单位", "ENABLED")
        ));
        IndicatorSaveRequest request = new IndicatorSaveRequest();
        request.setLevel(2);
        request.setParentId(1L);
        request.setName("绩效目标表规范性");
        request.setExtractMode("LLM");

        BizIndicator created = service.create(request, "李晨霞");

        assertThat(created.getCode()).isEqualTo("IMPL-003");
        assertThat(created.getStatus()).isEqualTo(BizIndicator.STATUS_DRAFT);
        assertThat(created.getReferenced()).isZero();
        assertThat(created.getPromptExtract())
                .contains("绩效目标表规范性")
                .contains("不得编造")
                .doesNotContain("以 JSON 输出", "\"值\"", "\"依据片段\"");
        verify(indicatorMapper).insert(created);
    }

    @Test
    @DisplayName("空分类首个指标编码从 001 开始")
    void shouldStartIndicatorSequenceAtOne() {
        when(indicatorMapper.selectById(1L)).thenReturn(category(1L, "CUS01", "自定义指标"));
        when(indicatorMapper.selectCount(any())).thenReturn(0L);
        when(indicatorMapper.selectList(any())).thenReturn(List.of());
        IndicatorSaveRequest request = new IndicatorSaveRequest();
        request.setLevel(2);
        request.setParentId(1L);
        request.setName("首个指标");

        BizIndicator created = service.create(request, "李晨霞");

        assertThat(created.getShortCode()).isEqualTo("001");
        assertThat(created.getCode()).isEqualTo("CUS01-001");
    }

    @Test
    @DisplayName("保存配置时拒绝修改指标编码")
    void shouldRejectCodeChangeOnUpdate() {
        BizIndicator indicator = item(11L, 1L, "IMPL-001", "业主单位", "ENABLED");
        indicator.setExtractMode("LLM");
        when(indicatorMapper.selectById(11L)).thenReturn(indicator);
        when(indicatorMapper.selectCount(any())).thenReturn(0L);
        IndicatorSaveRequest request = new IndicatorSaveRequest();
        request.setCode("IMPL-999");
        request.setName("业主单位");

        assertThatThrownBy(() -> service.update(11L, request, "李晨霞"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("不可修改");
        verify(indicatorMapper, never()).updateById(any(BizIndicator.class));
    }

    @Test
    @DisplayName("启用前缺少提取配置时拒绝保存")
    void shouldRejectEnableWithoutConfig() {
        when(indicatorMapper.selectById(11L)).thenReturn(item(11L, 1L, "IMPL-A01", "项目名称", "DRAFT"));
        when(indicatorMapper.selectCount(any())).thenReturn(0L);
        IndicatorSaveRequest request = new IndicatorSaveRequest();
        request.setName("项目名称");
        request.setStatus("ENABLED");
        request.setExtractMode(null);

        assertThatThrownBy(() -> service.update(11L, request, "李晨霞"))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("提取方式");
        verify(indicatorMapper, never()).updateById(any(BizIndicator.class));
    }

    @Test
    @DisplayName("调整归属重新编码并同步同义词组编码")
    void shouldMoveIndicatorAndSyncSynonymCode() {
        BizIndicator current = item(11L, 1L, "IMPL-A01", "项目名称", "ENABLED");
        current.setDocName("《实施方案》");
        current.setPromptExtract("请从《实施方案》中提取项目名称");
        BizIndicator target = category(2L, "FIN", "财评报告指标");
        target.setDocName("《财务评价报告》");
        when(indicatorMapper.selectById(11L)).thenReturn(current);
        when(indicatorMapper.selectById(2L)).thenReturn(target);
        when(indicatorMapper.selectList(any())).thenReturn(List.of());
        BizIndicatorSynonym group = new BizIndicatorSynonym();
        group.setId(9L);
        group.setIndicatorId(11L);
        when(synonymMapper.selectList(any())).thenReturn(List.of(group));
        IndicatorMoveRequest request = new IndicatorMoveRequest();
        request.setTargetParentId(2L);
        request.setKeepCode(false);

        BizIndicator moved = service.move(11L, request, "李晨霞");

        assertThat(moved.getCode()).isEqualTo("FIN-001");
        assertThat(moved.getCategory()).isEqualTo("FIN");
        assertThat(moved.getPromptExtract()).contains("《财务评价报告》");
        assertThat(group.getIndicatorCode()).isEqualTo("FIN-001");
        verify(synonymMapper).updateById(group);
    }

    @Test
    @DisplayName("被流程引用的指标不可删除")
    void shouldRejectDeleteReferencedIndicator() {
        BizIndicator indicator = item(11L, 1L, "IMPL-A01", "项目名称", "ENABLED");
        indicator.setReferenced(1);
        when(indicatorMapper.selectById(11L)).thenReturn(indicator);

        assertThatThrownBy(() -> service.delete(11L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("引用");
        verify(indicatorMapper, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("Excel 导入预览校验分类、空名称与文件内重名")
    void shouldPreviewImportWithValidation() throws Exception {
        when(indicatorMapper.selectList(any())).thenReturn(List.of(
                category(1L, "IMPL", "实施方案指标")
        ));
        MockMultipartFile file = workbook();

        IndicatorImportPreviewVO preview = service.importPreview(file);

        assertThat(preview.getTotal()).isEqualTo(3);
        assertThat(preview.getOkCount()).isEqualTo(1);
        assertThat(preview.getSkipCount()).isEqualTo(2);
        assertThat(preview.getRows())
                .extracting(row -> row.getReason())
                .contains("文件内重名", "分类不存在");
        assertThat(preview.getRows().get(0).getPreCode()).isEqualTo("IMPL-001");
    }

    @Test
    @DisplayName("导入模板包含标准表头、示例页和下拉选项数据")
    void shouldBuildImportTemplate() throws Exception {
        when(indicatorMapper.selectList(any())).thenReturn(List.of(
                category(1L, "IMPL", "实施方案指标"),
                category(4L, "UNIT", "单位填报数据")
        ));
        when(dictItemMapper.selectListWithTenantFallback(any())).thenReturn(List.of(
                dictItem("indicator_fragment_mode", "KB", "知识库检索"),
                dictItem("indicator_extract_mode", "LLM", "大模型提取"),
                dictItem("indicator_extract_mode", "SQL", "SQL提取")
        ));

        byte[] bytes = service.importTemplate();

        assertThat(bytes).isNotEmpty();
        try (org.apache.poi.ss.usermodel.Workbook workbook =
                     WorkbookFactory.create(new java.io.ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheet("指标导入");
            assertThat(sheet).isNotNull();
            assertThat(sheet.getRow(0).getCell(0).getStringCellValue()).isEqualTo("一级分类");
            assertThat(sheet.getRow(0).getCell(2).getStringCellValue()).isEqualTo("片段提取方式");
            assertThat(workbook.getSheet("填写示例")).isNotNull();
            assertThat(workbook.getSheet("选项")).isNotNull();
            assertThat(sheet.getDataValidations()).hasSize(3);
        }
    }

    private SysDictItem dictItem(String typeCode, String code, String name) {
        SysDictItem item = new SysDictItem();
        item.setTypeCode(typeCode);
        item.setCode(code);
        item.setName(name);
        item.setStatus(1);
        return item;
    }

    @Test
    @DisplayName("SQL 指标试提取返回取数结果且不写入指标值")
    void shouldTestSqlIndicator() {
        BizIndicator indicator = item(11L, 1L, "IMPL-A01", "项目总投资", "ENABLED");
        indicator.setExtractMode("SQL");
        indicator.setFieldName("t_project_total_invest");
        indicator.setSqlText("SELECT total_invest FROM t_project_info WHERE project_code = :code");
        when(indicatorMapper.selectById(11L)).thenReturn(indicator);
        IndicatorTestRequest request = new IndicatorTestRequest();
        request.setProjectCode("3401002026001");

        IndicatorTestResultVO result = service.test(11L, request);

        assertThat(result.getMode()).isEqualTo("SQL");
        assertThat(result.getConfidence()).isEqualByComparingTo("0.99");
        assertThat(result.getSourceFragment()).contains("t_project_total_invest");
        assertThat(result.getMessage()).contains("3401002026001");
        verify(indicatorMapper, never()).updateById(any(BizIndicator.class));
    }

    @Test
    @DisplayName("LLM 指标试提取委托真实提取服务并映射结果")
    void shouldTestLlmIndicatorViaExtractService() {
        BizIndicator indicator = item(11L, 1L, "IMPL-A01", "项目总投资", "ENABLED");
        indicator.setExtractMode("LLM");
        indicator.setDocName("《实施方案》");
        when(indicatorMapper.selectById(11L)).thenReturn(indicator);
        IndicatorExtractService.Result extracted = new IndicatorExtractService.Result();
        extracted.setValue("45,300");
        extracted.setUnit("万元");
        extracted.setSourceDoc("《实施方案》");
        extracted.setSourcePage(3);
        extracted.setSourceFragment("本项目总投资 45,300 万元");
        extracted.setConfidence(new java.math.BigDecimal("0.9200"));
        extracted.setMessage("真实提取完成（模型 Qwen3.5）");
        when(extractService.extractOne(eq(indicator), any(), isNull())).thenReturn(extracted);

        IndicatorTestRequest request = new IndicatorTestRequest();
        request.setSample("本项目总投资 45,300 万元");

        IndicatorTestResultVO result = service.test(11L, request);

        assertThat(result.getMode()).isEqualTo("LLM");
        assertThat(result.getValue()).isEqualTo("45,300");
        assertThat(result.getUnit()).isEqualTo("万元");
        assertThat(result.getSourcePage()).isEqualTo(3);
        assertThat(result.getConfidence()).isEqualByComparingTo("0.9200");
        assertThat(result.getMessage()).contains("真实提取完成").contains("试提取不写入");
        verify(extractService).extractOne(eq(indicator), any(), isNull());
    }

    @Test
    @DisplayName("上传本地材料后解析文本并走试提取，来源显示上传文件名")
    void shouldTestUploadedMaterial() {
        BizIndicator indicator = item(12L, 1L, "FIN-B01", "项目名称", "ENABLED");
        indicator.setExtractMode("LLM");
        when(indicatorMapper.selectById(12L)).thenReturn(indicator);

        IndicatorExtractService.Result extracted = new IndicatorExtractService.Result();
        extracted.setValue("XX水库工程项目");
        extracted.setSourceDoc("指标默认材料名");
        extracted.setSourceFragment("项目名称：XX水库工程项目");
        extracted.setConfidence(new java.math.BigDecimal("0.8800"));
        extracted.setMessage("真实提取完成");
        when(extractService.extractTrialOne(eq(indicator), any(), isNull(), eq("提取项目名称"))).thenReturn(extracted);

        MockMultipartFile file = new MockMultipartFile(
                "file", "本地材料.txt", "text/plain", "项目名称：XX水库工程项目".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        IndicatorTestResultVO result = service.testUpload(12L, file, "提取项目名称");

        assertThat(result.getValue()).isEqualTo("XX水库工程项目");
        assertThat(result.getSourceDoc()).isEqualTo("本地材料.txt");
        assertThat(result.getMessage()).contains("本地上传材料已解析").contains("试提取不写入");
        // 页面输入的 AI 指标提取提示词作为本次提取词透传给提取服务
        verify(extractService).extractTrialOne(
                eq(indicator), org.mockito.ArgumentMatchers.contains("XX水库工程"), isNull(), eq("提取项目名称"));
    }

    @Test
    @DisplayName("保存配置未指定片段提取方式时默认知识库检索")
    void shouldDefaultFragmentModeToKbOnUpdate() {
        BizIndicator indicator = item(14L, 1L, "IMPL-A06", "本年度申请发行债券金额", "ENABLED");
        when(indicatorMapper.selectById(14L)).thenReturn(indicator);
        when(indicatorMapper.selectCount(any())).thenReturn(0L);
        IndicatorSaveRequest request = new IndicatorSaveRequest();
        request.setName("本年度申请发行债券金额");
        request.setExtractMode("LLM");
        request.setStatus("ENABLED");
        request.setPromptExtract("提取本年度申请发行债券金额");

        service.update(14L, request, "李晨霞");

        assertThat(indicator.getFragmentMode()).isEqualTo(BizIndicator.FRAGMENT_MODE_KB);
        verify(indicatorMapper).updateById(indicator);
    }

    @Test
    @DisplayName("SQL 指标不允许上传材料试提取")
    void shouldRejectUploadForSqlIndicator() {
        BizIndicator indicator = item(13L, 1L, "FIN-B04", "项目总投资", "ENABLED");
        indicator.setExtractMode("SQL");
        when(indicatorMapper.selectById(13L)).thenReturn(indicator);
        MockMultipartFile file = new MockMultipartFile(
                "file", "a.txt", "text/plain", "内容".getBytes(java.nio.charset.StandardCharsets.UTF_8));

        assertThatThrownBy(() -> service.testUpload(13L, file))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("SQL");
        verify(extractService, never()).extractTrialOne(any(), any(), any(), any());
    }

    private MockMultipartFile workbook() throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("指标");
            Row header = sheet.createRow(0);
            String[] headers = { "一级分类", "指标名称", "片段提取方式", "提取方式", "说明" };
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            writeRow(sheet.createRow(1), "实施方案指标", "绩效目标表完整性");
            writeRow(sheet.createRow(2), "实施方案指标", "绩效目标表完整性");
            writeRow(sheet.createRow(3), "不存在的分类", "资本金到位金额");
            workbook.write(out);
            return new MockMultipartFile("file", "指标导入模板.xlsx",
                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", out.toByteArray());
        }
    }

    private void writeRow(Row row, String category, String name) {
        row.createCell(0).setCellValue(category);
        row.createCell(1).setCellValue(name);
    }

    private BizIndicator category(Long id, String code, String name) {
        BizIndicator indicator = new BizIndicator();
        indicator.setId(id);
        indicator.setParentId(0L);
        indicator.setLevel(1);
        indicator.setCategory(code);
        indicator.setCode(code);
        indicator.setShortCode(code);
        indicator.setName(name);
        indicator.setStatus(BizIndicator.STATUS_ENABLED);
        return indicator;
    }

    private BizIndicator item(Long id, Long parentId, String code, String name, String status) {
        BizIndicator indicator = new BizIndicator();
        indicator.setId(id);
        indicator.setParentId(parentId);
        indicator.setLevel(2);
        indicator.setCategory("IMPL");
        indicator.setCode(code);
        indicator.setShortCode(code.substring(code.indexOf('-') + 1));
        indicator.setName(name);
        indicator.setStatus(status);
        indicator.setReferenced(0);
        indicator.setExtractMode("LLM");
        indicator.setFragmentMode("KB");
        return indicator;
    }
}
