package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectMaterialVO;

/**
 * 项目申报材料：维护项目材料清单与上传状态，并在必传材料由「未补齐」转为「已补齐」时
 * 发布 {@link cn.com.css.biz.event.ProjectDataReadyEvent#MATERIAL_READY} 事件，供任务自动触发消费。
 */
public interface ProjectMaterialService {

    /** 查询项目材料清单与补齐情况。 */
    ProjectMaterialVO materials(Long projectId);

    /** 新增材料条目（必传标记可指定）。 */
    ProjectMaterialVO add(Long projectId, String fileName, String fileSize, Integer requiredFlag);

    /** 标记材料已上传 / 撤销上传。 */
    ProjectMaterialVO markUploaded(Long projectId, Long fileId, boolean uploaded);

    /** 删除材料条目。 */
    ProjectMaterialVO remove(Long projectId, Long fileId);
}
