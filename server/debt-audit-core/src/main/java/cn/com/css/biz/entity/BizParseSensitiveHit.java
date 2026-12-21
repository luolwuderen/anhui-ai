package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_parse_sensitive_hit")
public class BizParseSensitiveHit {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long parseTaskId;
    private String word;
    private String category;
    private String level;
    private String action;
    private String snippet;
    private LocalDateTime createTime;
}
