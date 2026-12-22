package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_reviewer_region")
public class BizReviewerRegion {

    public static final String TIER_CITY = "CITY";
    public static final String TIER_PROVINCE = "PROVINCE";

    @TableId(type = IdType.AUTO)
    private Long id;
    private Long tenantId;
    private Long userId;
    private String regionCode;
    private String reviewerTier;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
