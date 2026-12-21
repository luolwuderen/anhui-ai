package cn.com.css.biz.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Data
public class RuleCaseRunVO {

    private Long caseId;
    private String caseNo;
    private String caseType;
    private String title;
    private String expectedConclusion;
    private String actualConclusion;
    private String message;
    private boolean passed;
    private LocalDateTime runTime;

    @Data
    public static class Summary {
        private int total;
        private int passed;
        private int failed;
        private List<RuleCaseRunVO> details = new ArrayList<>();
    }
}
