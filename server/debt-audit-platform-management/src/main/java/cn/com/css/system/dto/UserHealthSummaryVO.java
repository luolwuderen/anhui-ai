package cn.com.css.system.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 账号安全体检汇总：锁定、待授权、长期未登录、未分配角色四类异常。
 */
@Data
public class UserHealthSummaryVO {

    private int inactiveDays;
    private long total;
    private long locked;
    private long pending;
    private long inactive;
    private long noRole;
    private List<UserHealthVO> users = new ArrayList<>();
}
