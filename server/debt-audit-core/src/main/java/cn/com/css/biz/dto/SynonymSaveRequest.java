package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class SynonymSaveRequest {

    @NotNull(message = "请选择指标")
    private Long indicatorId;
    private String status;
    private String scope;
    private String remark;
    @NotEmpty(message = "请至少录入一个同义词")
    private List<String> words;
}
