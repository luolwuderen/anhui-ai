package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizRuleProjectRule;
import cn.com.css.biz.entity.BizRuleRiskRule;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class ConclusionConfigVO {

    private List<ConclusionElemVO> elems = new ArrayList<>();
    private List<BizRuleProjectRule> projectRules = new ArrayList<>();
    private List<BizRuleRiskRule> riskRules = new ArrayList<>();
    private String riskBackup;
    private List<String> keyRuleCodes = new ArrayList<>();
}
