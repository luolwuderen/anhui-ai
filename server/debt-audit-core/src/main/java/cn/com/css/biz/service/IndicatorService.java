package cn.com.css.biz.service;

import cn.com.css.biz.dto.IndicatorImportPreviewVO;
import cn.com.css.biz.dto.IndicatorImportRow;
import cn.com.css.biz.dto.IndicatorMoveRequest;
import cn.com.css.biz.dto.IndicatorOptionVO;
import cn.com.css.biz.dto.IndicatorSaveRequest;
import cn.com.css.biz.dto.IndicatorTestRequest;
import cn.com.css.biz.dto.IndicatorTestResultVO;
import cn.com.css.biz.dto.IndicatorTreeVO;
import cn.com.css.biz.entity.BizIndicator;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/**
 * 指标库：两级指标树、配置维护、层级归属调整、Excel 导入与试提取。
 * 试提取不写入正式指标值，仅用于校验指标配置是否正确。
 */
public interface IndicatorService {

    IndicatorTreeVO tree(String category, String keyword);

    List<IndicatorOptionVO> options();

    BizIndicator get(Long id);

    BizIndicator create(IndicatorSaveRequest request, String operator);

    BizIndicator update(Long id, IndicatorSaveRequest request, String operator);

    BizIndicator updateStatus(Long id, String status, String operator);

    BizIndicator move(Long id, IndicatorMoveRequest request, String operator);

    void delete(Long id);

    /**
     * 生成指标导入模板（含表头、示例和分类/提取方式下拉）。
     */
    byte[] importTemplate();

    /**
     * Excel 导入预览：解析模板并逐行校验分类、重名与文件内重复，预分配指标编码。
     */
    IndicatorImportPreviewVO importPreview(MultipartFile file);

    /**
     * 导入入库：只处理预览通过的行，按分类自动编码并继承分类的提取配置。
     */
    int importConfirm(List<IndicatorImportRow> rows, String operator);

    /**
     * 试提取：SQL 取数 / 片段定位 / 大模型提取返回结果，不写入正式指标值。
     */
    IndicatorTestResultVO test(Long id, IndicatorTestRequest request);

    /**
     * 上传本地材料并立即试提取：文件只在请求内解析，不写入材料库或正式指标值。
     * promptExtract 为空时回退使用指标已保存的 AI 指标提取提示词。
     */
    IndicatorTestResultVO testUpload(Long id, MultipartFile file, String promptExtract);

    /**
     * 兼容旧调用入口：不传提取提示词时使用指标已保存的配置。
     */
    default IndicatorTestResultVO testUpload(Long id, MultipartFile file) {
        return testUpload(id, file, null);
    }
}
