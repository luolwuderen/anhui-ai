package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizRuleConclusionItem;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class ConclusionElemVO {

    private Long id;
    private String scope;
    private String code;
    private String name;
    private String elemType;
    private Integer required;
    private String description;
    private String prompt;
    private String textTemplate;
    private Integer showFlag;
    private Integer sortNo;
    private String status;
    private List<BizRuleConclusionItem> items = new ArrayList<>();
}
