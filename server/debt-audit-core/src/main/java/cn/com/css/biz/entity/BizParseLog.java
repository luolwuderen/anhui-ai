package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_parse_log")
public class BizParseLog {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long parseTaskId;
    private String level;
    private String content;
    private LocalDateTime createTime;
}
