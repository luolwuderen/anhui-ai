package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizRuleStrategy;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class StrategyVO {

    private BizRuleStrategy strategy;
    private List<RuleTreeVO.RuleLiteVO> rules = new ArrayList<>();

    public Long getId() {
        return strategy == null ? null : strategy.getId();
    }
}
