package cn.com.css.system.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 导入预检结果：确认落库前先给出新增、跳过与异常明细。
 */
@Data
public class ImportPreviewVO {

    private int total;
    private int toCreate;
    private int skipped;
    private int invalid;
    private List<ImportPreviewRowVO> rows = new ArrayList<>();
}
