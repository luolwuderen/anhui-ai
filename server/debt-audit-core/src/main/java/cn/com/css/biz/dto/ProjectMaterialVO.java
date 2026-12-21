package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizProjectFile;
import lombok.Data;

import java.util.List;

/** 项目申报材料清单与补齐情况。 */
@Data
public class ProjectMaterialVO {

    private Long projectId;
    private String projectName;
    /** 必传材料条数 */
    private int requiredCount;
    /** 必传材料中已上传条数 */
    private int uploadedRequiredCount;
    /** 是否已补齐：存在必传材料且全部上传 */
    private boolean completed;
    private List<BizProjectFile> files;
}
