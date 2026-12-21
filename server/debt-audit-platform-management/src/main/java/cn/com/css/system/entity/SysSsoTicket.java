package cn.com.css.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_sso_ticket")
public class SysSsoTicket {

    @TableId(type = IdType.AUTO)
    private Long id;
    private String ticket;
    private String payload;
    private String signature;
    private LocalDateTime expireTime;
    private Integer used;
    private LocalDateTime usedTime;
    private LocalDateTime createTime;
}
