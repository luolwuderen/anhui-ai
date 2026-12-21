package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

@Data
public class ProjectBatchDeleteRequest {

    private List<Long> ids;
}
