package cn.com.css.system.dto;

import lombok.Data;

@Data
public class UpdateComplianceRequest {

    private String result;
    private String evidence;
    private String rectifyStatus;
    private String owner;
}
