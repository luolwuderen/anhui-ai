package cn.com.css.system.service;

import cn.com.css.system.dto.ImportPreviewVO;
import cn.com.css.system.dto.ImportResultVO;

import org.springframework.web.multipart.MultipartFile;

/**
 * 用户导入导出：支持 UTF-8 CSV 与 Excel，导入仅建待授权账号，口令与权限仍需按流程分配。
 */
public interface UserCsvService {

    String exportCsv(String keyword, Long deptId, Integer status, Long roleId,
        String sortField, String sortOrder);

    byte[] exportExcel(String keyword, Long deptId, Integer status, Long roleId,
        String sortField, String sortOrder);

    /**
     * 生成 Excel 导入模板：首行表头 + 示例行，列宽适配。
     */
    byte[] importTemplate();

    ImportResultVO importCsv(MultipartFile file);

    /**
     * 按扩展名分派：.xlsx/.xls 走 Excel 解析，其余按 UTF-8 CSV 解析。
     */
    ImportResultVO importFile(MultipartFile file);

    /**
     * 导入预检：只做校验不落库，逐行给出将新增、已存在跳过与异常明细。
     */
    ImportPreviewVO previewImport(MultipartFile file);
}
