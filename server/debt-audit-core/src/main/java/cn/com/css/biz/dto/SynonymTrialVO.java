package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SynonymTrialVO {

    private String normalized;
    private boolean matched;
    private String message;
    private List<SynonymHitVO> hits = new ArrayList<>();

    @Data
    public static class SynonymHitVO {
        private String word;
        private String indicatorCode;
        private String indicatorName;
        private Integer position;
    }
}
