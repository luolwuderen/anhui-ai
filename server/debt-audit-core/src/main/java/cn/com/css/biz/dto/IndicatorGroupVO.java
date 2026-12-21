package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizIndicator;
import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class IndicatorGroupVO {

    private Long id;
    private String code;
    private String category;
    private String name;
    private List<BizIndicator> items = new ArrayList<>();
}
