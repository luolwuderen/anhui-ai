package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_quality_sample")
public class BizQualitySample {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_DONE = "DONE";

    public static final String TYPE_RANDOM = "RANDOM";

    @TableId(type = IdType.AUTO)
    private Long id;
    private String sampleNo;
    private Long batchId;
    private Long pilotProjectId;
    private Long projectId;
    private String projectCode;
    private String projectName;
    private String dim;
    private Integer itemSort;
    private String aiConclusion;
    private String humanConclusion;
    private Integer consistent;
    private String sampleType;
    private String status;
    private String diffReason;
    private String sampleBy;
    private LocalDateTime sampleTime;
    private String reviewer;
    private LocalDateTime reviewTime;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
