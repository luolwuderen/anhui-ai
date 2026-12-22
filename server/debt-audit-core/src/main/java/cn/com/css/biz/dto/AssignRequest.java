package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class AssignRequest {

    @NotEmpty(message = "请选择需要分配的项目")
    private List<Item> items;

    @NotNull(message = "请选择审核人员")
    private Long assigneeId;

    /** SINGLE / REGION，默认 SINGLE。 */
    private String assignType;

    private String comment;

    @Data
    public static class Item {
        @NotNull(message = "任务 ID 不能为空")
        private Long taskId;

        @NotNull(message = "项目 ID 不能为空")
        private Long projectId;
    }
}
