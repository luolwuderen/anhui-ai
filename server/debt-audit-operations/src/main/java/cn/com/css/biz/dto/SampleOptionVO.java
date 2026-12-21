package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SampleOptionVO {

    private Long pilotProjectId;
    private Long projectId;
    private String projectCode;
    private String projectName;
    private List<ItemOption> items = new ArrayList<>();

    @Data
    public static class ItemOption {
        private Integer itemSort;
        private String dim;
        private String aiConclusion;
    }
}
