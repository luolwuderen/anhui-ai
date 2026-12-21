package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RagEvalCaseRequest {

    /** 限定知识库，为空表示全库检索 */
    private Long libId;

    @NotBlank(message = "请输入评测问题")
    @Size(max = 500, message = "评测问题不能超过 500 字")
    private String question;

    @NotBlank(message = "请填写期望要点")
    @Size(max = 500, message = "期望要点不能超过 500 字")
    private String expectedKeywords;

    /** 标准出处文档，为空则不参与引用准确率 */
    private Long expectedDocId;

    private Integer topK;

    private String status;

    @Size(max = 300, message = "备注不能超过 300 字")
    private String remark;
}
