package cn.com.css.biz.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * 报告 PDF 与电子签章参数。
 * 字体路径为空时按内置候选清单自动探测（macOS / 常见 Linux 发行版）；
 * 签章接口地址为空时仅做摘要留痕，不伪造电子签章。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.report")
public class ReportPdfProperties {

    /** 中文字体文件路径（TTF），为空时自动探测 */
    private String pdfFontPath = "";

    /** 电子签章服务地址，为空表示未接入 */
    private String signUrl = "";

    /** 调用签章服务的凭据（作为 Authorization: Bearer 发送） */
    private String signKey = "";

    /** 签章服务超时（毫秒） */
    private int signTimeoutMs = 3000;
}
