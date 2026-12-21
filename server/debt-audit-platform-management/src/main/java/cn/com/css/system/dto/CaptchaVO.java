package cn.com.css.system.dto;

import lombok.Data;

@Data
public class CaptchaVO {

    private String key;
    /** data:image/png;base64,... */
    private String image;
}
