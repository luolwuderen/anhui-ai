package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 数据对接同步项目明细：一次抽取 / 回传批次的逐项目留痕。
 */
@Data
@TableName("biz_sync_log_item")
public class BizSyncLogItem {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long logId;
    private Long projectId;
    private String projectCode;
    private String projectName;
    private String projectBatch;
    private String reviewResult;
    private String status;
    private String message;
    private LocalDateTime createTime;
}
