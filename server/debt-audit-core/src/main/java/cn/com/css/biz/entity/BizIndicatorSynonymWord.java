package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_indicator_synonym_word")
public class BizIndicatorSynonymWord {

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long groupId;
    private String word;
    private Integer sortNo;
    private LocalDateTime createTime;
}
