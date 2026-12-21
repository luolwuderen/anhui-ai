package cn.com.css.biz.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("biz_kb_lib")
public class BizKbLib {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String name;
    private Long parentId;
    private String type;
    private String description;
    private String status;
    /** 归属范围：GLOBAL 全局（所有登录用户可见）/ PROJECT 项目（仅项目成员可见） */
    private String scope;
    /** 所属项目，scope=PROJECT 时必填 */
    private Long projectId;
    /** 所属区划，多个用逗号分隔 */
    private String regionCodes;
    /** 切片策略：PARAGRAPH / HEADING / CLAUSE / QA / TABLE / FIXED / CUSTOM，为空表示沿用全局策略 */
    private String sliceStrategy;
    /** 自定义切片参数 JSON，仅 sliceStrategy=CUSTOM 时使用 */
    private String sliceConfig;
    private Integer fileCount;
    private Integer chunkCount;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
