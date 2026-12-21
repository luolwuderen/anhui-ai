package cn.com.css.biz.service;

import java.time.LocalDateTime;

/**
 * 报告电子签章：可插拔签章服务。
 * 配置 app.report.sign-url 时调用第三方签章服务（POST 报告编号 + 正文 SM3 + 操作人 + 时间）；
 * 未配置时仅生成摘要留痕（sign_mode = HASH），不伪造电子签章。
 */
public interface ReportSignService {

    public static final String MODE_HASH = "HASH";

    public static final String MODE_CA = "CA";

    /**
     * 签章结果：mode=CA 表示第三方签章已完成；mode=HASH 表示仅摘要留痕（未接入签章）。
     */
    public record SignResult(String mode, String signNo, String signOrg, LocalDateTime signTime,
                             String contentSm3, byte[] sealImage) {
    }

    SignResult sign(String reportNo, String contentSm3, String operator, LocalDateTime signedAt);
}
