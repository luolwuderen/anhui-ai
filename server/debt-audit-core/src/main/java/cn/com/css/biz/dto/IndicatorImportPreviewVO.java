package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class IndicatorImportPreviewVO {

    private int total;
    private int okCount;
    private int skipCount;
    private List<IndicatorImportRow> rows = new ArrayList<>();
}
