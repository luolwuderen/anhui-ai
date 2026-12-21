package cn.com.css.system.dto;

import lombok.Data;

@Data
public class UpdateAcceptanceRequest {

    private String result;
    private String executor;
    private String defectLevel;
    private String remark;
}
