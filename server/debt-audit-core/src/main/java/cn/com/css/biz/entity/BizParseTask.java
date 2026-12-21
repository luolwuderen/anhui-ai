package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("biz_parse_task")
public class BizParseTask {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_PARSING = "PARSING";
    public static final String STATUS_SUCCESS = "SUCCESS";
    public static final String STATUS_FAILED = "FAILED";

    /** 解析方式：调用真实解析服务 */
    public static final String METHOD_REAL = "REAL";
    /** 解析方式：未接入服务 / 未提供文件 / 调用失败，本地兜底并标注非真实 */
    public static final String METHOD_LOCAL = "LOCAL_FALLBACK";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long projectId;
    private String projectName;
    private String fileName;
    private String fileType;
    /** 文件访问地址：真实解析时传入，未接入解析服务或未提供时为空 */
    private String fileUrl;
    private String parseRoute;
    private String docType;
    private BigDecimal docTypeConfidence;
    private String classifyMethod;
    private String status;
    private Integer pageCount;
    private Integer tableCount;
    private Integer stampCount;
    private Integer textLength;
    private BigDecimal confidence;
    /** REAL 真实解析服务 / LOCAL_FALLBACK 本地兜底（标注非真实） */
    private String parseMethod;
    /** 解析结构化结果 JSON（版面块 / 表格 / 印章详情） */
    private String resultJson;
    private Integer elapsedMs;
    private Integer retryCount;
    private String failReason;
    private LocalDateTime createTime;
    private LocalDateTime finishTime;
}
