package cn.com.css.system.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

@Data
@AllArgsConstructor
public class SsoTicketVO {

    private String ticket;
    private int expireSeconds;
}
