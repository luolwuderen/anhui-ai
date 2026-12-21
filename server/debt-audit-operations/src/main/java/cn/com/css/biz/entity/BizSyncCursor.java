package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_sync_cursor")
public class BizSyncCursor {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String bizType;
    private String cursorValue;
    private String remark;
    private LocalDateTime updateTime;
}
