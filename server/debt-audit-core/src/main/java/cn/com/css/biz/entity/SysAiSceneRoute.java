package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * AI 场景 → 供应商路由覆盖：providerCode 为空表示跟随全局默认供应商。
 */
@Data
@TableName("sys_ai_scene_route")
public class SysAiSceneRoute {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String scene;
    private String providerCode;
    private LocalDateTime updateTime;
}
