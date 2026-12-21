package cn.com.css.biz.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class IndicatorMoveRequest {

    @NotNull(message = "请选择目标分类")
    private Long targetParentId;
    /** true=保留原编码，false=按目标分类重新编码 */
    private boolean keepCode;
}
