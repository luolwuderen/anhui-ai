package cn.com.css.system.dto;

import lombok.Data;

/**
 * 导出结果：控制器据此设置下载文件名与响应体，条数与留痕由服务层一并记录。
 */
@Data
public class AuditExportFile {

    private byte[] content;
    private String fileName;
    private long rowCount;
    private String conditionText;
}
