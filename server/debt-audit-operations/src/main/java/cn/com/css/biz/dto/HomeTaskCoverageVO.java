package cn.com.css.biz.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

/**
 * 首页已纳入任务的项目覆盖明细。
 */
@Data
public class HomeTaskCoverageVO {

    private Long taskId;
    private String taskName;
    private String publishStatus;
    private Integer projectCount;
    private String execRound;
    /** 项目范围：按条件归集 / 导入清单 / 未设置 */
    private String rangeLabel;
    /** 任务配置 JSON，仅用于推导项目范围，不返回前端 */
    @JsonIgnore
    private String configJson;
}
