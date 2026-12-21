package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 哈希链校验行：只读取 id、前后哈希与时间，用于链式关系比对。
 */
@Data
public class AuditHashRowVO {

    private Long id;
    private String prevHash;
    private String hash;
    private LocalDateTime createTime;
}
