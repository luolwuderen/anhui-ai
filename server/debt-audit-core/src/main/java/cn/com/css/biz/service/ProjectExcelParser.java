package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectImportRow;
import cn.com.css.common.exception.BizException;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * 项目清单解析：支持 .xlsx / .xls / .csv，解析后按行给出校验结果供前端预览。
 */
@Component
public class ProjectExcelParser {

    private static final String[] HEADERS = {
            "项目编码", "项目名称", "申报单位", "申请金额（万元）", "项目类型", "资金投向领域", "区划", "申报批次", "债券期限"
    };

    public List<ProjectImportRow> parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要导入的项目清单文件");
        }
        String name = file.getOriginalFilename() == null ? "" : file.getOriginalFilename().toLowerCase();
        try {
            if (name.endsWith(".xlsx") || name.endsWith(".xls")) {
                return parseExcel(file);
            }
            if (name.endsWith(".csv")) {
                return parseCsv(file);
            }
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException("项目清单解析失败：" + e.getMessage());
        }
        throw new BizException("仅支持 .xlsx / .xls / .csv 格式文件");
    }

    private List<ProjectImportRow> parseExcel(MultipartFile file) throws Exception {
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            if (sheet == null || sheet.getLastRowNum() < 1) {
                throw new BizException("项目清单为空，请检查文件内容");
            }
            DataFormatter formatter = new DataFormatter();
            Map<String, Integer> headerIndex = readHeader(sheet.getRow(0), formatter);
            List<ProjectImportRow> rows = new ArrayList<>();
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (row == null) {
                    continue;
                }
                Map<String, String> values = new HashMap<>();
                for (String header : HEADERS) {
                    Integer index = headerIndex.get(header);
                    values.put(header, index == null ? "" : formatter.formatCellValue(row.getCell(index)).trim());
                }
                if (values.values().stream().allMatch(String::isBlank)) {
                    continue;
                }
                rows.add(toRow(values));
            }
            if (rows.isEmpty()) {
                throw new BizException("未解析到有效数据行");
            }
            return rows;
        }
    }

    private List<ProjectImportRow> parseCsv(MultipartFile file) throws Exception {
        List<List<String>> records = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isBlank()) {
                    records.add(splitCsvLine(line));
                }
            }
        }
        if (records.size() < 2) {
            throw new BizException("项目清单为空，请检查文件内容");
        }
        List<String> header = records.get(0);
        Map<String, Integer> headerIndex = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            headerIndex.put(header.get(i).replace("\uFEFF", "").trim(), i);
        }
        List<ProjectImportRow> rows = new ArrayList<>();
        for (int r = 1; r < records.size(); r++) {
            List<String> record = records.get(r);
            Map<String, String> values = new HashMap<>();
            for (String key : HEADERS) {
                Integer index = headerIndex.get(key);
                values.put(key, index == null || index >= record.size() ? "" : record.get(index).trim());
            }
            rows.add(toRow(values));
        }
        return rows;
    }

    private Map<String, Integer> readHeader(Row headerRow, DataFormatter formatter) {
        Map<String, Integer> headerIndex = new HashMap<>();
        if (headerRow != null) {
            for (Cell cell : headerRow) {
                headerIndex.put(formatter.formatCellValue(cell).trim(), cell.getColumnIndex());
            }
        }
        return headerIndex;
    }

    private ProjectImportRow toRow(Map<String, String> values) {
        ProjectImportRow row = new ProjectImportRow();
        row.setProjectCode(values.get("项目编码"));
        row.setProjectName(values.get("项目名称"));
        row.setUnit(values.get("申报单位"));
        row.setProjectType(values.get("项目类型"));
        row.setFundField(values.get("资金投向领域"));
        row.setRegion(values.get("区划"));
        row.setBatch(values.get("申报批次"));
        row.setBondTerm(trimToNull(values.get("债券期限")));
        String amount = values.get("申请金额（万元）");
        List<String> missing = new ArrayList<>();
        if (isBlank(row.getProjectCode())) {
            missing.add("项目编码");
        }
        if (isBlank(row.getProjectName())) {
            missing.add("项目名称");
        }
        if (isBlank(row.getUnit())) {
            missing.add("申报单位");
        }
        if (isBlank(amount)) {
            missing.add("申请金额");
        }
        if (!missing.isEmpty()) {
            row.setValid(false);
            row.setReason("缺少必填列：" + String.join("、", missing));
            return row;
        }
        try {
            row.setApplyAmount(new BigDecimal(amount.replace(",", "").trim()));
            row.setValid(true);
        } catch (NumberFormatException e) {
            row.setValid(false);
            row.setReason("申请金额格式不正确");
        }
        return row;
    }

    private List<String> splitCsvLine(String line) {
        List<String> values = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (c == ',' && !quoted) {
                values.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        values.add(current.toString());
        return values;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
