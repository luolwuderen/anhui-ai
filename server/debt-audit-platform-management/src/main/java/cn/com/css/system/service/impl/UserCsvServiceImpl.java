package cn.com.css.system.service.impl;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.datascope.service.DataScopeService;
import cn.com.css.system.dto.CreateUserRequest;
import cn.com.css.system.dto.ImportPreviewRowVO;
import cn.com.css.system.dto.ImportPreviewVO;
import cn.com.css.system.dto.ImportResultVO;
import cn.com.css.system.dto.UserVO;
import cn.com.css.system.entity.SysDept;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysDeptMapper;
import cn.com.css.system.mapper.SysDictItemMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.service.UserCsvService;
import cn.com.css.system.service.UserService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * {@link UserCsvService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class UserCsvServiceImpl implements UserCsvService {

    private static final int MAX_ROWS = 500;
    private static final int MAX_EXPORT = 5000;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String[] HEADERS = {"账号", "姓名", "部门编码", "手机号"};

    private final SysUserMapper userMapper;
    private final SysDeptMapper deptMapper;
    private final SysDictItemMapper dictItemMapper;
    private final DataScopeService dataScopeService;
    private final UserService userService;

    @Override
    public String exportCsv(String keyword, Long deptId, Integer status, Long roleId,
                            String sortField, String sortOrder) {
        List<UserVO> users = loadForExport(keyword, deptId, status, roleId, sortField, sortOrder);
        boolean masked = !dataScopeService.resolveCurrent().unrestricted();
        Map<String, String> statusNames = statusNames();

        StringBuilder csv = new StringBuilder("\uFEFF");
        csv.append("账号,姓名,部门,手机号,状态,角色,最近登录\n");
        for (UserVO user : users) {
            String phone = masked ? maskPhone(user.getPhone()) : user.getPhone();
            csv.append(csvCell(user.getUsername())).append(',')
                    .append(csvCell(user.getRealName())).append(',')
                    .append(csvCell(user.getDeptName())).append(',')
                    .append(csvCell(phone)).append(',')
                    .append(csvCell(statusNames.getOrDefault(String.valueOf(user.getStatus()), "未知"))).append(',')
                    .append(csvCell(user.getRoleNames())).append(',')
                    .append(csvCell(user.getLastLoginTime() == null
                            ? "" : user.getLastLoginTime().format(TIME_FORMAT)))
                    .append('\n');
        }
        return csv.toString();
    }

    @Override
    public byte[] exportExcel(String keyword, Long deptId, Integer status, Long roleId,
                              String sortField, String sortOrder) {
        List<UserVO> users = loadForExport(keyword, deptId, status, roleId, sortField, sortOrder);
        boolean masked = !dataScopeService.resolveCurrent().unrestricted();
        Map<String, String> statusNames = statusNames();
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("用户列表");
            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            headerStyle.setFont(font);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

            String[] headers = {"账号", "姓名", "部门", "手机号", "状态", "角色", "最近登录"};
            Row headerRow = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) {
                headerRow.createCell(i).setCellValue(headers[i]);
                headerRow.getCell(i).setCellStyle(headerStyle);
            }

            int rowIndex = 1;
            for (UserVO user : users) {
                Row row = sheet.createRow(rowIndex++);
                row.createCell(0).setCellValue(nullSafe(user.getUsername()));
                row.createCell(1).setCellValue(nullSafe(user.getRealName()));
                row.createCell(2).setCellValue(nullSafe(user.getDeptName()));
                row.createCell(3).setCellValue(nullSafe(masked ? maskPhone(user.getPhone()) : user.getPhone()));
                row.createCell(4).setCellValue(statusNames.getOrDefault(String.valueOf(user.getStatus()), "未知"));
                row.createCell(5).setCellValue(nullSafe(user.getRoleNames()));
                row.createCell(6).setCellValue(user.getLastLoginTime() == null
                        ? "" : user.getLastLoginTime().format(TIME_FORMAT));
            }
            int[] widths = {16, 12, 22, 16, 10, 24, 20};
            for (int i = 0; i < widths.length; i++) {
                sheet.setColumnWidth(i, widths[i] * 256);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new BizException("导出 Excel 失败，请稍后重试");
        }
    }

    @Override
    public byte[] importTemplate() {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("用户导入模板");
            CellStyle headerStyle = workbook.createCellStyle();
            Font font = workbook.createFont();
            font.setBold(true);
            headerStyle.setFont(font);
            headerStyle.setFillForegroundColor(IndexedColors.GREY_25_PERCENT.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.length; i++) {
                header.createCell(i).setCellValue(HEADERS[i]);
                header.getCell(i).setCellStyle(headerStyle);
            }
            Row sample = sheet.createRow(1);
            sample.createCell(0).setCellValue("SW001");
            sample.createCell(1).setCellValue("张三");
            sample.createCell(2).setCellValue("340000-02");
            sample.createCell(3).setCellValue("13800000000");
            int[] widths = {18, 14, 22, 16};
            for (int i = 0; i < widths.length; i++) {
                sheet.setColumnWidth(i, widths[i] * 256);
            }
            workbook.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new BizException("生成导入模板失败，请稍后重试");
        }
    }

    private List<UserVO> loadForExport(String keyword, Long deptId, Integer status, Long roleId,
                                       String sortField, String sortOrder) {
        return userMapper.selectUserPage(new Page<>(1, MAX_EXPORT), keyword, deptId, status, roleId,
                UserService.resolveSortField(sortField), UserService.isAsc(sortField, sortOrder)).getRecords();
    }

    private String nullSafe(String value) {
        return value == null ? "" : value;
    }

    @Override
    public ImportResultVO importCsv(MultipartFile file) {
        return importFile(file);
    }

    @Override
    public ImportResultVO importFile(MultipartFile file) {
        return importRecords(parseRows(file));
    }

    @Override
    public ImportPreviewVO previewImport(MultipartFile file) {
        List<ParsedRow> rows = parseRows(file);
        Set<String> existed = existingUsernames(rows);
        Set<String> seen = new HashSet<>();
        Map<String, SysDept> deptCache = new HashMap<>();
        ImportPreviewVO preview = new ImportPreviewVO();
        preview.setTotal(rows.size());
        for (ParsedRow row : rows) {
            ImportPreviewRowVO item = new ImportPreviewRowVO();
            item.setLineNo(row.lineNo);
            item.setUsername(row.username);
            item.setRealName(row.realName);
            item.setDeptCode(row.deptCode);
            item.setPhone(row.phone);
            classify(row, existed, seen, deptCache, item);
            if ("ok".equals(item.getLevel())) {
                preview.setToCreate(preview.getToCreate() + 1);
            } else if ("skip".equals(item.getLevel())) {
                preview.setSkipped(preview.getSkipped() + 1);
            } else {
                preview.setInvalid(preview.getInvalid() + 1);
            }
            preview.getRows().add(item);
        }
        return preview;
    }

    private void classify(ParsedRow row, Set<String> existed, Set<String> seen,
                          Map<String, SysDept> deptCache, ImportPreviewRowVO item) {
        if (row.username.isEmpty() || row.realName.isEmpty() || row.deptCode.isEmpty()) {
            mark(item, "必填项缺失", "error", "账号、姓名、部门编码不能为空");
            return;
        }
        if (!UserService.isUsernameValid(row.username)) {
            mark(item, "账号格式错误", "error", "账号需以字母开头，3-20 位字母、数字或下划线");
            return;
        }
        if (existed.contains(row.username)) {
            mark(item, "已存在跳过", "skip", "账号已在系统中，导入时自动跳过");
            return;
        }
        if (!seen.add(row.username)) {
            mark(item, "已存在跳过", "skip", "文件内账号重复，仅第一条生效");
            return;
        }
        SysDept dept = deptCache.computeIfAbsent(row.deptCode, code -> deptMapper.selectOne(
                new LambdaQueryWrapper<SysDept>().eq(SysDept::getCode, code).last("limit 1")));
        if (dept == null) {
            mark(item, "部门编码不存在", "error", "部门编码 " + row.deptCode + " 在系统中不存在");
            return;
        }
        if (!UserService.isPhoneValid(row.phone)) {
            mark(item, "手机号格式错误", "error", "手机号需为 11 位大陆手机号");
            return;
        }
        mark(item, "将新增", "ok", "导入后为待授权账号，需分配角色后方可登录");
    }

    private void mark(ImportPreviewRowVO item, String result, String level, String message) {
        item.setResult(result);
        item.setLevel(level);
        item.setMessage(message);
    }

    private Set<String> existingUsernames(List<ParsedRow> rows) {
        List<String> names = rows.stream().map(row -> row.username)
                .filter(name -> !name.isEmpty()).distinct().toList();
        if (names.isEmpty()) {
            return Set.of();
        }
        List<SysUser> users = userMapper.selectList(new QueryWrapper<SysUser>()
                .select("username")
                .in("username", names));
        if (users == null) {
            return Set.of();
        }
        return users.stream().map(SysUser::getUsername).collect(Collectors.toSet());
    }

    private ImportResultVO importRecords(List<ParsedRow> rows) {
        ImportResultVO result = new ImportResultVO();
        Map<String, SysDept> deptCache = new HashMap<>();
        Set<String> existed = existingUsernames(rows);
        Set<String> seen = new HashSet<>();
        for (ParsedRow row : rows) {
            if (row.username.isEmpty() || row.realName.isEmpty() || row.deptCode.isEmpty()) {
                fail(result, row.lineNo, "账号、姓名、部门编码不能为空");
                continue;
            }
            if (existed.contains(row.username)) {
                result.setSkipped(result.getSkipped() + 1);
                continue;
            }
            if (!seen.add(row.username)) {
                result.setSkipped(result.getSkipped() + 1);
                continue;
            }
            SysDept dept = deptCache.computeIfAbsent(row.deptCode, code -> deptMapper.selectOne(
                    new LambdaQueryWrapper<SysDept>().eq(SysDept::getCode, code).last("limit 1")));
            if (dept == null) {
                fail(result, row.lineNo, "部门编码不存在：" + row.deptCode);
                continue;
            }
            CreateUserRequest request = new CreateUserRequest();
            request.setUsername(row.username);
            request.setRealName(row.realName);
            request.setDeptId(dept.getId());
            request.setPhone(row.phone.isEmpty() ? null : row.phone);
            try {
                userService.create(request);
                result.setSuccess(result.getSuccess() + 1);
            } catch (BizException e) {
                fail(result, row.lineNo, e.getMessage());
            }
        }
        return result;
    }

    /**
     * 解析导入文件：校验表头与行数上限，返回带行号的原始数据行。
     */
    private List<ParsedRow> parseRows(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请上传 CSV 或 Excel 文件");
        }
        String fileName = file.getOriginalFilename() == null
                ? "" : file.getOriginalFilename().toLowerCase();
        List<SourceRow> records = fileName.endsWith(".xlsx") || fileName.endsWith(".xls")
                ? readExcelRecords(file) : readRecords(file);
        if (records.size() < 2) {
            throw new BizException("文件中没有数据行，请使用模板填写后导入");
        }
        Map<String, Integer> headerIndex = new HashMap<>();
        List<String> header = records.get(0).cells();
        for (int i = 0; i < header.size(); i++) {
            headerIndex.put(header.get(i).replace("\uFEFF", "").trim(), i);
        }
        for (String column : HEADERS) {
            if (!headerIndex.containsKey(column)) {
                throw new BizException("缺少表头列：" + column + "，请使用导入模板");
            }
        }
        if (records.size() - 1 > MAX_ROWS) {
            throw new BizException("单次最多导入 " + MAX_ROWS + " 个账号");
        }
        List<ParsedRow> rows = new ArrayList<>();
        for (int r = 1; r < records.size(); r++) {
            SourceRow source = records.get(r);
            List<String> record = source.cells();
            String username = cell(record, headerIndex.get("账号"));
            String realName = cell(record, headerIndex.get("姓名"));
            String deptCode = cell(record, headerIndex.get("部门编码"));
            String phone = cell(record, headerIndex.get("手机号"));
            if (username.isEmpty() && realName.isEmpty() && deptCode.isEmpty()) {
                continue;
            }
            rows.add(new ParsedRow(source.lineNo(), username, realName, deptCode, phone));
        }
        return rows;
    }

    /**
     * 导入原始行：行号为文件中的真实行号（1 起），便于用户按行回查修改。
     */
    private record ParsedRow(int lineNo, String username, String realName, String deptCode, String phone) {
    }

    /**
     * 文件原始行：保留物理行号，跳过的空行不影响后续行号。
     */
    private record SourceRow(int lineNo, List<String> cells) {
    }

    private void fail(ImportResultVO result, int lineNo, String message) {
        result.setFailed(result.getFailed() + 1);
        result.getErrors().add("第 " + lineNo + " 行：" + message);
    }

    private List<SourceRow> readRecords(MultipartFile file) {
        List<SourceRow> records = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            String line;
            int lineNo = 0;
            while ((line = reader.readLine()) != null) {
                lineNo++;
                if (!line.isBlank()) {
                    records.add(new SourceRow(lineNo, splitCsvLine(line)));
                }
            }
        } catch (Exception e) {
            throw new BizException("文件解析失败，请确认是 UTF-8 编码的 CSV 文件");
        }
        return records;
    }

    /**
     * 读取首个工作表的文本值，空行跳过，单元格按显示值格式化以保留手机号等长数字。
     */
    private List<SourceRow> readExcelRecords(MultipartFile file) {
        List<SourceRow> records = new ArrayList<>();
        DataFormatter formatter = new DataFormatter();
        try (Workbook workbook = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = workbook.getSheetAt(0);
            for (Row row : sheet) {
                List<String> cells = new ArrayList<>();
                boolean blank = true;
                for (int c = 0; c < Math.max(row.getLastCellNum(), 0); c++) {
                    String value = formatter.formatCellValue(row.getCell(c));
                    if (!value.isBlank()) {
                        blank = false;
                    }
                    cells.add(value);
                }
                if (!blank) {
                    records.add(new SourceRow(row.getRowNum() + 1, cells));
                }
            }
        } catch (Exception e) {
            throw new BizException("文件解析失败，请确认是 Excel 文件且首行为表头");
        }
        return records;
    }

    private List<String> splitCsvLine(String line) {
        List<String> cells = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (quoted && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    quoted = !quoted;
                }
            } else if (ch == ',' && !quoted) {
                cells.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        cells.add(current.toString());
        return cells;
    }

    private String cell(List<String> record, Integer index) {
        if (index == null || index >= record.size()) {
            return "";
        }
        return record.get(index).replace("\uFEFF", "").trim();
    }

    private String csvCell(String value) {
        if (value == null || value.isEmpty()) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }

    private Map<String, String> statusNames() {
        return dictItemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                        .eq(SysDictItem::getTypeCode, "user_status"))
                .stream()
                .collect(Collectors.toMap(SysDictItem::getCode, SysDictItem::getName,
                        (a, b) -> a, LinkedHashMap::new));
    }

    private String maskPhone(String phone) {
        if (phone == null || phone.length() < 7) {
            return phone;
        }
        return phone.substring(0, 3) + "****" + phone.substring(phone.length() - 4);
    }
}
