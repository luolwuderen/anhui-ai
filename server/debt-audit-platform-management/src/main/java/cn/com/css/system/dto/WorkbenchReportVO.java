package cn.com.css.system.dto;

import lombok.Data;

/**
 * 三员工作台摘要：服务端按当前真实数据生成自包含 HTML，前端只做预览与下载。
 */
@Data
public class WorkbenchReportVO {

    private String type;
    private String title;
    private String rangeLabel;
    private String generatedAt;
    private String html;
}
