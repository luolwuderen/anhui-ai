package cn.com.css.biz.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

@Data
public class PilotTaskOptionVO {

    private Long taskId;
    private String taskName;
    private String batch;
    private Integer projectCount;
    private List<ProjectOption> projects = new ArrayList<>();

    @Data
    public static class ProjectOption {
        private Long id;
        private String projectCode;
        private String projectName;
        private String unit;
        private String projectType;
        private BigDecimal applyAmount;
        private Integer materialCompleteness;
    }
}
