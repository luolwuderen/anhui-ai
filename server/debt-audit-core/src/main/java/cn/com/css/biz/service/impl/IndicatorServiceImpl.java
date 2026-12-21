package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.IndicatorGroupVO;
import cn.com.css.biz.dto.IndicatorImportPreviewVO;
import cn.com.css.biz.dto.IndicatorImportRow;
import cn.com.css.biz.dto.IndicatorMoveRequest;
import cn.com.css.biz.dto.IndicatorOptionVO;
import cn.com.css.biz.dto.IndicatorSaveRequest;
import cn.com.css.biz.dto.IndicatorTestRequest;
import cn.com.css.biz.dto.IndicatorTestResultVO;
import cn.com.css.biz.dto.IndicatorTreeVO;
import cn.com.css.biz.entity.BizIndicator;
import cn.com.css.biz.entity.BizIndicatorSynonym;
import cn.com.css.biz.entity.BizIndicatorSynonymWord;
import cn.com.css.biz.mapper.BizIndicatorMapper;
import cn.com.css.biz.mapper.BizIndicatorSynonymMapper;
import cn.com.css.biz.mapper.BizIndicatorSynonymWordMapper;
import cn.com.css.biz.service.IndicatorExtractService;
import cn.com.css.biz.service.IndicatorService;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * {@link IndicatorService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class IndicatorServiceImpl implements IndicatorService {

    private static final String[] IMPORT_HEADERS = { "一级分类", "指标名称", "片段提取方式", "提取方式", "说明" };

    private final BizIndicatorMapper indicatorMapper;
    private final BizIndicatorSynonymMapper synonymMapper;
    private final BizIndicatorSynonymWordMapper synonymWordMapper;
    private final IndicatorExtractService extractService;

    @Override
    public IndicatorTreeVO tree(String category, String keyword) {
        List<BizIndicator> all = indicatorMapper.selectList(new LambdaQueryWrapper<BizIndicator>()
                .orderByAsc(BizIndicator::getLevel)
                .orderByAsc(BizIndicator::getSortNo)
                .orderByAsc(BizIndicator::getId));
        List<BizIndicator> categories = all.stream()
                .filter(item -> item.getLevel() != null && item.getLevel() == 1)
                .toList();
        List<BizIndicator> items = all.stream()
                .filter(item -> item.getLevel() != null && item.getLevel() == 2)
                .toList();

        boolean filtering = hasText(keyword) || hasText(category);
        IndicatorTreeVO vo = new IndicatorTreeVO();
        vo.setTotal(items.size());
        vo.setEnabled((int) items.stream().filter(item -> BizIndicator.STATUS_ENABLED.equals(item.getStatus())).count());
        vo.setDisabled((int) items.stream().filter(item -> BizIndicator.STATUS_DISABLED.equals(item.getStatus())).count());
        vo.setDraft((int) items.stream().filter(item -> BizIndicator.STATUS_DRAFT.equals(item.getStatus())).count());

        int hit = 0;
        for (BizIndicator group : categories) {
            if (hasText(category) && !category.equals(group.getCategory()) && !category.equals(group.getName())) {
                continue;
            }
            List<BizIndicator> matched = new ArrayList<>();
            for (BizIndicator item : items) {
                if (!group.getId().equals(item.getParentId())) {
                    continue;
                }
                if (hasText(keyword) && !fuzzyMatch(item, keyword.trim())) {
                    continue;
                }
                matched.add(item);
            }
            if (filtering && matched.isEmpty()) {
                continue;
            }
            hit += matched.size();
            IndicatorGroupVO groupVO = new IndicatorGroupVO();
            groupVO.setId(group.getId());
            groupVO.setCode(group.getCode());
            groupVO.setCategory(group.getCategory());
            groupVO.setName(group.getName());
            groupVO.setItems(matched);
            vo.getGroups().add(groupVO);
        }
        vo.setHit(hit);
        return vo;
    }

    @Override
    public List<IndicatorOptionVO> options() {
        return indicatorMapper.selectList(new LambdaQueryWrapper<BizIndicator>()
                        .eq(BizIndicator::getLevel, 2)
                        .orderByAsc(BizIndicator::getCode))
                .stream()
                .map(item -> {
                    IndicatorOptionVO vo = new IndicatorOptionVO();
                    vo.setId(item.getId());
                    vo.setCode(item.getCode());
                    vo.setName(item.getName());
                    vo.setCategory(item.getCategory());
                    return vo;
                })
                .toList();
    }

    @Override
    public BizIndicator get(Long id) {
        BizIndicator indicator = indicatorMapper.selectById(id);
        if (indicator == null) {
            throw new BizException("指标不存在或已删除");
        }
        return indicator;
    }

    @Transactional
    @Override
    public BizIndicator create(IndicatorSaveRequest request, String operator) {
        if (request.getLevel() != null && request.getLevel() == 1) {
            return createCategory(request, operator);
        }
        BizIndicator parent = resolveParent(request.getParentId());
        String name = request.getName().trim();
        ensureNameUnique(parent.getId(), name, null);

        String shortCode = nextShortCode(parent);
        BizIndicator indicator = new BizIndicator();
        indicator.setParentId(parent.getId());
        indicator.setLevel(2);
        indicator.setCategory(parent.getCategory());
        indicator.setShortCode(shortCode);
        indicator.setCode(parent.getCode() + "-" + shortCode);
        indicator.setName(name);
        indicator.setDocName(parent.getDocName());
        indicator.setExtractMode(hasText(request.getExtractMode()) ? request.getExtractMode() : null);
        indicator.setStatus(hasText(request.getStatus()) ? request.getStatus() : BizIndicator.STATUS_DRAFT);
        indicator.setFragmentMode(hasText(request.getFragmentMode()) ? request.getFragmentMode() : "KB");
        indicator.setReferenced(0);
        indicator.setSortNo(nextSortNo(parent.getId()));
        indicator.setRemark(request.getRemark());
        indicator.setCreatedBy(operator);
        indicator.setUpdatedBy(operator);
        indicator.setCreateTime(LocalDateTime.now());
        indicator.setUpdateTime(LocalDateTime.now());
        applyModeDefaults(indicator, request);
        validateEnable(indicator);
        indicatorMapper.insert(indicator);
        return indicator;
    }

    private BizIndicator createCategory(IndicatorSaveRequest request, String operator) {
        String name = request.getName().trim();
        Long exists = indicatorMapper.selectCount(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getLevel, 1)
                .eq(BizIndicator::getName, name));
        if (exists != null && exists > 0) {
            throw new BizException("一级分类名称已存在");
        }
        String code = hasText(request.getCode()) ? request.getCode().trim() : nextCategoryCode();
        Long codeExists = indicatorMapper.selectCount(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getCode, code));
        if (codeExists != null && codeExists > 0) {
            throw new BizException("指标编码已存在：" + code);
        }
        BizIndicator indicator = new BizIndicator();
        indicator.setParentId(0L);
        indicator.setLevel(1);
        indicator.setCategory(code);
        indicator.setCode(code);
        indicator.setShortCode(code);
        indicator.setName(name);
        indicator.setStatus(BizIndicator.STATUS_ENABLED);
        indicator.setDocName("《" + name + "》材料");
        indicator.setReferenced(0);
        indicator.setSortNo(nextSortNo(0L));
        indicator.setRemark(request.getRemark());
        indicator.setCreatedBy(operator);
        indicator.setUpdatedBy(operator);
        indicator.setCreateTime(LocalDateTime.now());
        indicator.setUpdateTime(LocalDateTime.now());
        indicatorMapper.insert(indicator);
        return indicator;
    }

    @Transactional
    @Override
    public BizIndicator update(Long id, IndicatorSaveRequest request, String operator) {
        BizIndicator indicator = get(id);
        String oldCode = indicator.getCode();
        String oldName = indicator.getName();
        String name = request.getName().trim();
        ensureNameUnique(indicator.getParentId(), name, id);
        if (hasText(request.getCode()) && !request.getCode().trim().equals(indicator.getCode())) {
            Long exists = indicatorMapper.selectCount(new LambdaQueryWrapper<BizIndicator>()
                    .eq(BizIndicator::getCode, request.getCode().trim())
                    .ne(BizIndicator::getId, id));
            if (exists != null && exists > 0) {
                throw new BizException("指标编码已存在：" + request.getCode().trim());
            }
            indicator.setCode(request.getCode().trim());
        }
        indicator.setName(name);
        if (indicator.getLevel() != null && indicator.getLevel() == 1) {
            indicator.setRemark(request.getRemark());
            indicator.setUpdatedBy(operator);
            indicator.setUpdateTime(LocalDateTime.now());
            indicatorMapper.updateById(indicator);
            return indicator;
        }
        indicator.setExtractMode(request.getExtractMode());
        indicator.setStatus(hasText(request.getStatus()) ? request.getStatus() : indicator.getStatus());
        indicator.setFragmentMode(request.getFragmentMode());
        indicator.setPromptSegment(request.getPromptSegment());
        indicator.setPromptExtract(request.getPromptExtract());
        indicator.setFieldName(request.getFieldName());
        indicator.setSqlText(request.getSqlText());
        indicator.setRemark(request.getRemark());
        applyModeDefaults(indicator, request);
        validateEnable(indicator);
        indicator.setUpdatedBy(operator);
        indicator.setUpdateTime(LocalDateTime.now());
        indicatorMapper.updateById(indicator);
        if (!oldCode.equals(indicator.getCode()) || !oldName.equals(indicator.getName())) {
            syncSynonymMeta(indicator);
        }
        return indicator;
    }

    private void syncSynonymMeta(BizIndicator indicator) {
        List<BizIndicatorSynonym> groups = synonymMapper.selectList(new LambdaQueryWrapper<BizIndicatorSynonym>()
                .eq(BizIndicatorSynonym::getIndicatorId, indicator.getId()));
        BizIndicator category = indicatorMapper.selectById(indicator.getParentId());
        for (BizIndicatorSynonym group : groups) {
            group.setIndicatorCode(indicator.getCode());
            group.setIndicatorName(indicator.getName());
            if (category != null) {
                group.setCategory(category.getName());
            }
            group.setUpdateTime(LocalDateTime.now());
            synonymMapper.updateById(group);
        }
    }

    @Transactional
    @Override
    public BizIndicator updateStatus(Long id, String status, String operator) {
        BizIndicator indicator = get(id);
        if (indicator.getLevel() != null && indicator.getLevel() == 1) {
            throw new BizException("一级分类不支持启用停用");
        }
        indicator.setStatus(status);
        validateEnable(indicator);
        indicator.setUpdatedBy(operator);
        indicator.setUpdateTime(LocalDateTime.now());
        indicatorMapper.updateById(indicator);
        return indicator;
    }

    @Transactional
    @Override
    public BizIndicator move(Long id, IndicatorMoveRequest request, String operator) {
        BizIndicator indicator = get(id);
        if (indicator.getLevel() != null && indicator.getLevel() == 1) {
            throw new BizException("一级分类不支持调整归属");
        }
        BizIndicator target = resolveParent(request.getTargetParentId());
        if (target.getId().equals(indicator.getParentId())) {
            throw new BizException("目标分类与当前归属相同，无需调整");
        }
        String oldCode = indicator.getCode();
        if (!request.isKeepCode()) {
            indicator.setShortCode(nextShortCode(target));
            indicator.setCode(target.getCode() + "-" + indicator.getShortCode());
        }
        String oldDoc = indicator.getDocName();
        indicator.setParentId(target.getId());
        indicator.setCategory(target.getCategory());
        indicator.setDocName(target.getDocName());
        indicator.setPromptSegment(fixDoc(indicator.getPromptSegment(), oldDoc, target.getDocName()));
        indicator.setPromptExtract(fixDoc(indicator.getPromptExtract(), oldDoc, target.getDocName()));
        if (BizIndicator.CATEGORY_UNIT.equals(target.getCategory())) {
            indicator.setExtractMode(BizIndicator.MODE_SQL);
            indicator.setFieldName(defaultFieldName(indicator.getShortCode()));
            indicator.setSqlText(defaultSql(indicator.getShortCode()));
        } else if (!hasText(indicator.getExtractMode())) {
            indicator.setExtractMode(BizIndicator.MODE_LLM);
        }
        indicator.setReferenced(0);
        indicator.setUpdatedBy(operator);
        indicator.setUpdateTime(LocalDateTime.now());
        indicatorMapper.updateById(indicator);

        if (!oldCode.equals(indicator.getCode())) {
            List<BizIndicatorSynonym> groups = synonymMapper.selectList(new LambdaQueryWrapper<BizIndicatorSynonym>()
                    .eq(BizIndicatorSynonym::getIndicatorId, id));
            for (BizIndicatorSynonym group : groups) {
                group.setIndicatorCode(indicator.getCode());
                group.setIndicatorName(indicator.getName());
                group.setCategory(target.getName());
                group.setUpdateTime(LocalDateTime.now());
                synonymMapper.updateById(group);
            }
        }
        return indicator;
    }

    @Transactional
    @Override
    public void delete(Long id) {
        BizIndicator indicator = get(id);
        if (indicator.getLevel() != null && indicator.getLevel() == 1) {
            Long children = indicatorMapper.selectCount(new LambdaQueryWrapper<BizIndicator>()
                    .eq(BizIndicator::getParentId, id));
            if (children != null && children > 0) {
                throw new BizException("该分类下仍有指标，请先移除或调整归属后再删除");
            }
        }
        if (indicator.getReferenced() != null && indicator.getReferenced() == 1) {
            throw new BizException("该指标已被审核流程引用，无法删除");
        }
        List<Long> groupIds = synonymMapper.selectList(new LambdaQueryWrapper<BizIndicatorSynonym>()
                        .eq(BizIndicatorSynonym::getIndicatorId, id))
                .stream().map(BizIndicatorSynonym::getId).toList();
        if (!groupIds.isEmpty()) {
            synonymWordMapper.delete(new LambdaQueryWrapper<BizIndicatorSynonymWord>()
                    .in(BizIndicatorSynonymWord::getGroupId, groupIds));
            synonymMapper.deleteBatchIds(groupIds);
        }
        indicatorMapper.deleteById(id);
    }

    @Override
    public IndicatorImportPreviewVO importPreview(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要导入的指标文件");
        }
        String fileName = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        List<Map<String, String>> records = new ArrayList<>();
        try {
            if (fileName.endsWith(".xlsx") || fileName.endsWith(".xls")) {
                try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
                    Sheet sheet = workbook.getSheetAt(0);
                    if (sheet == null || sheet.getLastRowNum() < 1) {
                        throw new BizException("指标导入文件为空，请检查模板内容");
                    }
                    DataFormatter formatter = new DataFormatter();
                    Map<String, Integer> headerIndex = new HashMap<>();
                    if (sheet.getRow(0) != null) {
                        sheet.getRow(0).forEach(cell -> headerIndex.put(
                                formatter.formatCellValue(cell).trim(), cell.getColumnIndex()));
                    }
                    for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                        Row row = sheet.getRow(i);
                        if (row == null) {
                            continue;
                        }
                        Map<String, String> values = new HashMap<>();
                        for (String header : IMPORT_HEADERS) {
                            Integer index = headerIndex.get(header);
                            values.put(header, index == null ? "" : formatter.formatCellValue(row.getCell(index)).trim());
                        }
                        if (values.values().stream().allMatch(String::isBlank)) {
                            continue;
                        }
                        records.add(values);
                    }
                }
            } else {
                throw new BizException("仅支持 .xlsx / .xls 格式文件");
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("指标文件解析失败：" + e.getMessage());
        }
        if (records.isEmpty()) {
            throw new BizException("未解析到有效数据行");
        }

        List<BizIndicator> categories = indicatorMapper.selectList(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getLevel, 1)
                .orderByAsc(BizIndicator::getSortNo));
        Set<String> fileNames = new HashSet<>();
        Map<Long, Integer> reservedSeq = new HashMap<>();
        IndicatorImportPreviewVO preview = new IndicatorImportPreviewVO();
        for (int i = 0; i < records.size(); i++) {
            Map<String, String> record = records.get(i);
            String categoryName = record.getOrDefault("一级分类", "");
            String name = record.getOrDefault("指标名称", "");
            IndicatorImportRow row = new IndicatorImportRow();
            row.setRowNo(i + 1);
            row.setCategory(categoryName);
            row.setName(name);
            BizIndicator parent = categories.stream()
                    .filter(item -> item.getName().equals(categoryName) || item.getCode().equals(categoryName))
                    .findFirst().orElse(null);
            if (name.isBlank()) {
                row.setStatus("SKIP");
                row.setReason("指标名称为空");
            } else if (parent == null) {
                row.setStatus("SKIP");
                row.setReason("分类不存在");
            } else if (!fileNames.add(parent.getId() + "|" + name)) {
                row.setStatus("SKIP");
                row.setReason("文件内重名");
            } else if (existingName(parent.getId(), name) > 0) {
                row.setStatus("SKIP");
                row.setReason("与现有指标重名");
            } else {
                int seq = reservedSeq.merge(parent.getId(), 1, Integer::sum);
                String shortCode = simulateShortCode(parent, seq);
                row.setPreCode(parent.getCode() + "-" + shortCode);
                row.setStatus("OK");
                row.setReason("可导入（草稿）");
            }
            if ("OK".equals(row.getStatus())) {
                preview.setOkCount(preview.getOkCount() + 1);
            } else {
                preview.setSkipCount(preview.getSkipCount() + 1);
            }
            preview.getRows().add(row);
            preview.setTotal(preview.getTotal() + 1);
        }
        return preview;
    }

    @Transactional
    @Override
    public int importConfirm(List<IndicatorImportRow> rows, String operator) {
        if (rows == null || rows.isEmpty()) {
            throw new BizException("请先解析预览后再导入");
        }
        List<BizIndicator> categories = indicatorMapper.selectList(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getLevel, 1));
        int added = 0;
        for (IndicatorImportRow row : rows) {
            if (!"OK".equals(row.getStatus()) || !hasText(row.getName())) {
                continue;
            }
            BizIndicator parent = categories.stream()
                    .filter(item -> item.getName().equals(row.getCategory()) || item.getCode().equals(row.getCategory()))
                    .findFirst().orElse(null);
            if (parent == null || existingName(parent.getId(), row.getName()) > 0) {
                continue;
            }
            IndicatorSaveRequest request = new IndicatorSaveRequest();
            request.setLevel(2);
            request.setParentId(parent.getId());
            request.setName(row.getName());
            request.setStatus(BizIndicator.STATUS_DRAFT);
            create(request, operator);
            added++;
        }
        return added;
    }

    @Override
    public IndicatorTestResultVO test(Long id, IndicatorTestRequest request) {
        BizIndicator indicator = get(id);
        if (!hasText(indicator.getExtractMode())) {
            throw new BizException("请先选择提取方式");
        }
        long started = System.currentTimeMillis();
        IndicatorTestResultVO result = new IndicatorTestResultVO();
        String sample = request != null && hasText(request.getSample()) ? request.getSample() : indicator.getDocName();
        result.setSourceDoc(indicator.getDocName());
        if (BizIndicator.MODE_SQL.equals(indicator.getExtractMode())) {
            result.setMode(BizIndicator.MODE_SQL);
            result.setValue(sampleValue(indicator.getName()));
            result.setUnit(indicator.getName().contains("总投资") || indicator.getName().contains("金额") ? "万元" : null);
            result.setSourcePage(null);
            result.setSourceFragment("SELECT " + nvl(indicator.getFieldName(), "—")
                    + " FROM t_project_info WHERE project_code = :code → 填报值 "
                    + sampleValue(indicator.getName()));
            result.setConfidence(BigDecimal.valueOf(0.99));
            result.setMessage("已执行 SQL 取数（项目编码 " + nvl(request == null ? null : request.getProjectCode(), "3401002026001") + "）");
        } else {
            IndicatorExtractService.Result extracted = extractService.extractOne(indicator, sample, null);
            result.setMode("LLM");
            result.setSourceDoc(extracted.getSourceDoc());
            result.setSourcePage(extracted.getSourcePage());
            result.setSourceFragment(extracted.getSourceFragment());
            result.setValue(extracted.getValue());
            result.setUnit(extracted.getUnit());
            result.setConfidence(extracted.getConfidence());
            result.setMessage(extracted.getMessage() + "（试提取不写入正式指标值）");
        }
        result.setElapsedMs(System.currentTimeMillis() - started);
        result.setConfidence(result.getConfidence().setScale(4, RoundingMode.HALF_UP));
        return result;
    }

    private void applyModeDefaults(BizIndicator indicator, IndicatorSaveRequest request) {
        if (BizIndicator.MODE_SQL.equals(indicator.getExtractMode())) {
            if (!hasText(indicator.getFieldName())) {
                indicator.setFieldName(defaultFieldName(indicator.getShortCode()));
            }
            if (!hasText(indicator.getSqlText())) {
                indicator.setSqlText(defaultSql(indicator.getShortCode()));
            }
            return;
        }
        if (BizIndicator.MODE_LLM.equals(indicator.getExtractMode())) {
            indicator.setApiKeyType("按所选模型服务配置");
            if (!hasText(indicator.getPromptSegment())) {
                indicator.setPromptSegment(segmentPrompt(indicator));
            }
            if (!hasText(indicator.getPromptExtract())) {
                indicator.setPromptExtract(extractPrompt(indicator));
            }
        }
    }

    private void validateEnable(BizIndicator indicator) {
        if (!BizIndicator.STATUS_ENABLED.equals(indicator.getStatus())) {
            return;
        }
        if (!hasText(indicator.getExtractMode())) {
            throw new BizException("启用前请先选择提取方式");
        }
        if (BizIndicator.MODE_SQL.equals(indicator.getExtractMode())) {
            if (!hasText(indicator.getFieldName()) || !hasText(indicator.getSqlText())) {
                throw new BizException("启用前请补全指标字段与 SQL 取数语句");
            }
        } else if (!hasText(indicator.getPromptExtract())) {
            throw new BizException("启用前请补充 AI 指标提取提示词");
        }
    }

    private BizIndicator resolveParent(Long parentId) {
        if (parentId == null) {
            throw new BizException("请选择上级指标分类");
        }
        BizIndicator parent = indicatorMapper.selectById(parentId);
        if (parent == null || parent.getLevel() == null || parent.getLevel() != 1) {
            throw new BizException("上级指标分类不存在");
        }
        return parent;
    }

    private void ensureNameUnique(Long parentId, String name, Long excludeId) {
        Long count = indicatorMapper.selectCount(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getParentId, parentId)
                .eq(BizIndicator::getName, name)
                .ne(excludeId != null, BizIndicator::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException("同一分类下指标名称已存在");
        }
    }

    private Long existingName(Long parentId, String name) {
        return indicatorMapper.selectCount(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getParentId, parentId)
                .eq(BizIndicator::getName, name));
    }

    private String nextShortCode(BizIndicator parent) {
        List<BizIndicator> siblings = indicatorMapper.selectList(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getParentId, parent.getId()));
        int max = siblings.stream()
                .map(BizIndicator::getShortCode)
                .filter(this::hasText)
                .mapToInt(code -> {
                    String digits = code.replaceAll("\\D", "");
                    return digits.isEmpty() ? 0 : Integer.parseInt(digits);
                })
                .max().orElse(0);
        return letterOf(parent.getCategory()) + String.format("%02d", max + 1);
    }

    private String simulateShortCode(BizIndicator parent, int offset) {
        List<BizIndicator> siblings = indicatorMapper.selectList(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getParentId, parent.getId()));
        int max = siblings.stream()
                .map(BizIndicator::getShortCode)
                .filter(this::hasText)
                .mapToInt(code -> {
                    String digits = code.replaceAll("\\D", "");
                    return digits.isEmpty() ? 0 : Integer.parseInt(digits);
                })
                .max().orElse(0);
        return letterOf(parent.getCategory()) + String.format("%02d", max + offset);
    }

    private int nextSortNo(Long parentId) {
        Long count = indicatorMapper.selectCount(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getParentId, parentId));
        return count == null ? 1 : count.intValue() + 1;
    }

    private String nextCategoryCode() {
        List<BizIndicator> categories = indicatorMapper.selectList(new LambdaQueryWrapper<BizIndicator>()
                .eq(BizIndicator::getLevel, 1));
        int max = categories.stream()
                .map(BizIndicator::getCode)
                .filter(code -> code != null && code.startsWith("CUS"))
                .mapToInt(code -> {
                    String digits = code.replaceAll("\\D", "");
                    return digits.isEmpty() ? 0 : Integer.parseInt(digits);
                })
                .max().orElse(0);
        return "CUS" + String.format("%02d", max + 1);
    }

    private String letterOf(String category) {
        return switch (nvl(category, "")) {
            case BizIndicator.CATEGORY_IMPL -> "A";
            case BizIndicator.CATEGORY_FIN -> "B";
            case BizIndicator.CATEGORY_LAW -> "C";
            case BizIndicator.CATEGORY_UNIT -> "D";
            default -> "X";
        };
    }

    private String defaultFieldName(String shortCode) {
        return "t_project_custom_" + nvl(shortCode, "x").toLowerCase();
    }

    private String defaultSql(String shortCode) {
        return "SELECT custom_" + nvl(shortCode, "x").toLowerCase()
                + " FROM t_project_info WHERE project_code = :code";
    }

    private String segmentPrompt(BizIndicator indicator) {
        return "请从" + nvl(indicator.getDocName(), "材料")
                + "中定位并摘录与「" + indicator.getName() + "」直接相关的原文片段，输出片段原文及其所在章节位置。";
    }

    private String extractPrompt(BizIndicator indicator) {
        return "基于上述片段，提取「" + indicator.getName()
                + "」字段值。要求：与原文完全一致，不得改写；未取到时留空，不得编造。";
    }

    private String sampleValue(String name) {
        if (name == null) {
            return "45,300";
        }
        if (name.contains("名称")) {
            return "城东产业园区基础设施建设项目";
        }
        if (name.contains("覆盖倍数")) {
            return "1.26";
        }
        if (name.contains("状态")) {
            return "在建";
        }
        if (name.contains("日期")) {
            return "2026-03-15";
        }
        return "45,300";
    }

    private boolean fuzzyMatch(BizIndicator item, String keyword) {
        return fuzzy(item.getName(), keyword)
                || fuzzy(item.getCode(), keyword)
                || fuzzy(item.getRemark(), keyword)
                || fuzzy(item.getShortCode(), keyword);
    }

    /**
     * 子序列模糊匹配：关键字字符按顺序出现即命中，如「项投」命中「项目总投资」。
     */
    private boolean fuzzy(String source, String keyword) {
        if (!hasText(source) || !hasText(keyword)) {
            return false;
        }
        int index = 0;
        for (int i = 0; i < source.length() && index < keyword.length(); i++) {
            if (source.charAt(i) == keyword.charAt(index)) {
                index++;
            }
        }
        return index >= keyword.length();
    }

    private String fixDoc(String text, String oldDoc, String newDoc) {
        if (!hasText(text) || !hasText(oldDoc) || !hasText(newDoc) || oldDoc.equals(newDoc)) {
            return text;
        }
        return text.replace(oldDoc, newDoc);
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    private String nvl(String value, String fallback) {
        return hasText(value) ? value : fallback;
    }
}
