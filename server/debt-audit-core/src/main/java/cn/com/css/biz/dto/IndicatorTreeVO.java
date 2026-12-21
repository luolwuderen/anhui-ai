package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class IndicatorTreeVO {

    private List<IndicatorGroupVO> groups = new ArrayList<>();
    private int total;
    private int hit;
    private int enabled;
    private int disabled;
    private int draft;
}
