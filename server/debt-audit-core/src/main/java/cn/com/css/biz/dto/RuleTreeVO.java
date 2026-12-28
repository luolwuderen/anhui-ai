package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class RuleTreeVO {

    private int total;
    private int effective;
    private int disabled;
    private int draft;
    private int archived;
    private List<RuleGroupVO> groups = new ArrayList<>();
    private List<CategoryVO> categories = new ArrayList<>();

    @Data
    public static class CategoryVO {
        private Long id;
        private Long parentId;
        private String code;
        private String name;
        private Integer sortNo;
        private Integer ruleCount;
    }

    @Data
    public static class RuleGroupVO {
        private String analysisType;
        private int total;
        private int effective;
        private int disabled;
        private int draft;
        private int archived;
        private List<RuleLiteVO> rules = new ArrayList<>();
    }

    @Data
    public static class RuleLiteVO {
        private Long id;
        private String code;
        private String name;
        private String l1;
        private String l2;
        private String analysisType;
        private Long categoryId;
        private String ruleType;
        private String status;
        private Integer isKey;
        private String versionNo;
    }
}
