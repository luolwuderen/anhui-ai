package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对象核查处置：处置状态、说明、处置人与时间，随风险画像回显。
 */
@Data
public class AuditDisposalVO {

    private Long id;
    private String module;
    private String target;
    private String objectLabel;
    private String status;
    private String statusLabel;
    private String remark;
    private String handler;
    private LocalDateTime handleTime;
    private LocalDateTime createTime;
}
