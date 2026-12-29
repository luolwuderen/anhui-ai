package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_indicator")
public class BizIndicator {

    public static final String LEVEL_CATEGORY = "1";
    public static final String STATUS_ENABLED = "ENABLED";
    public static final String STATUS_DISABLED = "DISABLED";
    public static final String STATUS_DRAFT = "DRAFT";
    public static final String MODE_LLM = "LLM";
    public static final String MODE_SQL = "SQL";
    /** 片段提取方式默认值：知识库检索 */
    public static final String FRAGMENT_MODE_KB = "KB";
    public static final String CATEGORY_IMPL = "IMPL";
    public static final String CATEGORY_FIN = "FIN";
    public static final String CATEGORY_LAW = "LAW";
    public static final String CATEGORY_UNIT = "UNIT";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long parentId;
    private Integer level;
    private String category;
    private String code;
    private String shortCode;
    private String name;
    private String extractMode;
    private String status;
    private String fragmentMode;
    private String apiKeyType;
    private String promptSegment;
    private String promptExtract;
    private String fieldName;
    private String sqlText;
    private String docName;
    private Integer referenced;
    private Integer sortNo;
    private String remark;
    private String createdBy;
    private String updatedBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
