package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizProjectRuleExclude;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class StrategyResolveVO {

    private String projectType;
    private String fundField;
    private List<String> strategyNames = new ArrayList<>();
    private List<RuleTreeVO.RuleLiteVO> rules = new ArrayList<>();
    private List<BizProjectRuleExclude> excluded = new ArrayList<>();
}
