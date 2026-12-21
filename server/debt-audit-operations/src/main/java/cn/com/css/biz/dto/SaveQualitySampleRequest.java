package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SaveQualitySampleRequest {

    @NotNull(message = "请选择试点批次")
    private Long batchId;

    @NotNull(message = "请选择抽检项目")
    private Long pilotProjectId;

    @NotBlank(message = "请选择审核项")
    private String dim;

    private Integer itemSort;

    private String aiConclusion;

    @NotBlank(message = "请选择人工复核结论")
    private String humanConclusion;

    private String sampleType;

    private String diffReason;

    private String remark;
}
