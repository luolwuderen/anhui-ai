package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizRule;
import cn.com.css.biz.entity.BizRuleCase;
import cn.com.css.biz.entity.BizRuleOcrItem;
import cn.com.css.biz.entity.BizRuleSealItem;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class RuleDetailVO {

    private BizRule rule;
    private List<BizRuleSealItem> sealItems = new ArrayList<>();
    private List<BizRuleOcrItem> ocrItems = new ArrayList<>();
    private List<BizRuleCase> cases = new ArrayList<>();
    private int caseTotal;
}
