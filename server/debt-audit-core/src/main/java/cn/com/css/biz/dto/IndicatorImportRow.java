package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class IndicatorImportRow {

    private Integer rowNo;
    private String category;
    private String name;
    private String preCode;
    private String status;
    private String reason;
}
