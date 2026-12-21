package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 评审结果回传失败明细：成功回传后不再新增，未进入 biz_sync_result 的项目即为待重推。
 */
@Data
@TableName("biz_sync_result_error")
public class BizSyncResultError {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String batchNo;
    private Long runProjectId;
    private String errorCode;
    private String errorMessage;
    private Integer retryCount;
    private LocalDateTime createTime;
}
