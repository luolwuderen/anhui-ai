package cn.com.css.system.service;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.datascope.DataScopeFilter;
import cn.com.css.system.datascope.service.DataScopeService;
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
import cn.com.css.system.service.impl.UserCsvServiceImpl;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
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
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

@ExtendWith(MockitoExtension.class)
class UserCsvServiceTest {

    @Mock
    private SysUserMapper userMapper;
    @Mock
    private SysDeptMapper deptMapper;
    @Mock
    private SysDictItemMapper dictItemMapper;
    @Mock
    private DataScopeService dataScopeService;
    @Mock
    private UserService userService;

    private UserCsvService userCsvService;

    @BeforeEach
    void setUp() {
        userCsvService = new UserCsvServiceImpl(userMapper, deptMapper, dictItemMapper,
                dataScopeService, userService);
    }

    @Test
    @DisplayName("导出 CSV 含表头并使用字典状态名")
    void shouldExportCsvWithDictStatus() {
        UserVO user = new UserVO();
        user.setUsername("admin");
        user.setRealName("张伟");
        user.setDeptName("评审中心");
        user.setPhone("13800000001");
        user.setStatus(1);
        user.setRoleNames("系统管理员");
        Page<UserVO> page = new Page<>(1, 10);
        page.setRecords(List.of(user));
        when(userMapper.selectUserPage(any(), any(), any(), any(), any(), any(), anyBoolean())).thenReturn(page);
        when(dataScopeService.resolveCurrent()).thenReturn(DataScopeFilter.all());
        SysDictItem item = new SysDictItem();
        item.setCode("1");
        item.setName("启用");
        when(dictItemMapper.selectList(any())).thenReturn(List.of(item));

        String csv = userCsvService.exportCsv(null, null, null, null, null, null);

        assertThat(csv).startsWith("\uFEFF账号,姓名,部门,手机号,状态,角色,最近登录");
        assertThat(csv).contains("admin");
        assertThat(csv).contains("启用");
        assertThat(csv).contains("系统管理员");
    }

    @Test
    @DisplayName("导出沿用列表排序参数")
    void shouldExportWithSorting() {
        Page<UserVO> page = new Page<>(1, 10);
        page.setRecords(List.of());
        when(userMapper.selectUserPage(any(), any(), any(), any(), any(), any(), anyBoolean())).thenReturn(page);
        when(dataScopeService.resolveCurrent()).thenReturn(DataScopeFilter.all());
        when(dictItemMapper.selectList(any())).thenReturn(List.of());

        userCsvService.exportCsv(null, null, null, null, "lastLoginTime", "desc");

        verify(userMapper).selectUserPage(any(), any(), any(), any(), any(),
                eq("lastLoginTime"), eq(false));
    }

    @Test
    @DisplayName("受限数据范围导出时手机号脱敏")
    void shouldMaskPhoneWhenScopeRestricted() {
        UserVO user = new UserVO();
        user.setUsername("bizuser");
        user.setPhone("13800000004");
        user.setStatus(9);
        Page<UserVO> page = new Page<>(1, 10);
        page.setRecords(List.of(user));
        when(userMapper.selectUserPage(any(), any(), any(), any(), any(), any(), anyBoolean())).thenReturn(page);
        when(dataScopeService.resolveCurrent())
                .thenReturn(new DataScopeFilter(false, Set.of(2L), null));
        when(dictItemMapper.selectList(any())).thenReturn(List.of());

        String csv = userCsvService.exportCsv(null, null, null, null, null, null);

        assertThat(csv).contains("138****0004");
        assertThat(csv).doesNotContain("13800000004");
    }

    @Test
    @DisplayName("导入逐行反馈失败原因")
    void shouldReportImportFailures() {
        SysDept dept = new SysDept();
        dept.setId(2L);
        dept.setCode("340000-02");
        when(deptMapper.selectOne(any())).thenReturn(dept);
        doThrow(new BizException("账号已存在")).when(userService).create(any());
        String content = "账号,姓名,部门编码,手机号\nbizuser,李晨霞,340000-02,13800000004\n";
        MockMultipartFile file = new MockMultipartFile("file", "users.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));

        ImportResultVO result = userCsvService.importCsv(file);

        assertThat(result.getSuccess()).isZero();
        assertThat(result.getFailed()).isEqualTo(1);
        assertThat(result.getErrors().get(0)).contains("第 2 行").contains("账号已存在");
    }

    @Test
    @DisplayName("Excel 导入按表头解析并复用逐行校验")
    void shouldImportExcel() throws Exception {
        SysDept dept = new SysDept();
        dept.setId(2L);
        dept.setCode("340000-02");
        when(deptMapper.selectOne(any())).thenReturn(dept);
        byte[] content;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("用户");
            Row header = sheet.createRow(0);
            String[] headers = {"账号", "姓名", "部门编码", "手机号"};
            for (int i = 0; i < headers.length; i++) {
                header.createCell(i).setCellValue(headers[i]);
            }
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue("zhangsan");
            row.createCell(1).setCellValue("张三");
            row.createCell(2).setCellValue("340000-02");
            row.createCell(3).setCellValue(13800000000L);
            workbook.write(out);
            content = out.toByteArray();
        }
        MockMultipartFile file = new MockMultipartFile("file", "users.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", content);

        ImportResultVO result = userCsvService.importFile(file);

        assertThat(result.getSuccess()).isEqualTo(1);
        assertThat(result.getFailed()).isZero();
        verify(userService).create(org.mockito.ArgumentMatchers.argThat(request ->
                "zhangsan".equals(request.getUsername())
                        && "张三".equals(request.getRealName())
                        && "13800000000".equals(request.getPhone())));
    }

    @Test
    @DisplayName("缺少表头时拒绝导入")
    void shouldRejectMissingHeader() {
        String content = "账号,姓名\nbizuser,李晨霞\n";
        MockMultipartFile file = new MockMultipartFile("file", "users.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> userCsvService.importCsv(file))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("缺少表头列");
    }

    @Test
    @DisplayName("导入预检区分新增、已存在、手机号异常与部门缺失")
    void shouldPreviewImportWithoutPersisting() {
        SysDept dept = new SysDept();
        dept.setId(2L);
        dept.setCode("340000-02");
        when(deptMapper.selectOne(any())).thenReturn(dept, null);
        SysUser existed = new SysUser();
        existed.setUsername("admin");
        when(userMapper.selectList(any())).thenReturn(List.of(existed));
        String content = "账号,姓名,部门编码,手机号\n"
                + "newuser,张三,340000-02,13800000000\n"
                + "admin,管理员,340000-02,13800000001\n"
                + "badphone,李四,340000-02,123\n"
                + "nodept,王五,999999-99,13800000002\n";
        MockMultipartFile file = new MockMultipartFile("file", "users.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));

        ImportPreviewVO preview = userCsvService.previewImport(file);

        assertThat(preview.getTotal()).isEqualTo(4);
        assertThat(preview.getToCreate()).isEqualTo(1);
        assertThat(preview.getSkipped()).isEqualTo(1);
        assertThat(preview.getInvalid()).isEqualTo(2);
        assertThat(preview.getRows()).extracting(ImportPreviewRowVO::getResult)
                .containsExactly("将新增", "已存在跳过", "手机号格式错误", "部门编码不存在");
        verify(userService, never()).create(any());
    }

    @Test
    @DisplayName("导入预检标记文件内重复账号")
    void shouldPreviewDuplicateRowsInFile() {
        SysDept dept = new SysDept();
        dept.setId(2L);
        dept.setCode("340000-02");
        when(deptMapper.selectOne(any())).thenReturn(dept);
        when(userMapper.selectList(any())).thenReturn(List.of());
        String content = "账号,姓名,部门编码,手机号\n"
                + "dupuser,张三,340000-02,13800000000\n"
                + "dupuser,张三丰,340000-02,13800000001\n";
        MockMultipartFile file = new MockMultipartFile("file", "users.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));

        ImportPreviewVO preview = userCsvService.previewImport(file);

        assertThat(preview.getToCreate()).isEqualTo(1);
        assertThat(preview.getSkipped()).isEqualTo(1);
        assertThat(preview.getRows().get(1).getMessage()).contains("文件内账号重复");
    }

    @Test
    @DisplayName("导入行号按文件真实行号回显，空行不改变行号")
    void shouldUsePhysicalLineNumbers() {
        SysDept dept = new SysDept();
        dept.setId(2L);
        dept.setCode("340000-02");
        when(deptMapper.selectOne(any())).thenReturn(dept);
        doThrow(new BizException("账号已存在")).when(userService).create(any());
        String content = "账号,姓名,部门编码,手机号\n"
                + "\n"
                + "bizuser,李晨霞,340000-02,13800000004\n";
        MockMultipartFile file = new MockMultipartFile("file", "users.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));

        ImportResultVO result = userCsvService.importCsv(file);

        assertThat(result.getErrors().get(0)).startsWith("第 3 行");
    }

    @Test
    @DisplayName("导入时已存在账号计入跳过而非失败")
    void shouldCountSkippedOnImport() {
        SysUser existed = new SysUser();
        existed.setUsername("admin");
        when(userMapper.selectList(any())).thenReturn(List.of(existed));
        String content = "账号,姓名,部门编码,手机号\nadmin,管理员,340000-02,13800000001\n";
        MockMultipartFile file = new MockMultipartFile("file", "users.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));

        ImportResultVO result = userCsvService.importCsv(file);

        assertThat(result.getSkipped()).isEqualTo(1);
        assertThat(result.getFailed()).isZero();
        assertThat(result.getSuccess()).isZero();
        verify(userService, never()).create(any());
    }
}
