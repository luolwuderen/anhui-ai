package cn.com.css.system.dto;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 账号安全体检单行：命中异常原因用于列表标签与筛选。
 */
@Data
public class UserHealthVO {

    private Long id;
    private String username;
    private String realName;
    private String deptName;
    private Integer status;
    private LocalDateTime lastLoginTime;
    private LocalDateTime createTime;
    private LocalDateTime lockUntil;
    private Integer roleCount;
    private List<String> reasons = new ArrayList<>();
}
