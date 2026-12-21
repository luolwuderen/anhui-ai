package cn.com.css.system.service;

import cn.com.css.system.dto.AuditViewSaveRequest;
import cn.com.css.system.dto.AuditViewVO;

import java.util.List;

/**
 * 审计工作台检索视图：保存、还原、设为默认与删除，视图在审计管理员之间共享。
 * 仅存储筛选条件，不存储任何日志内容；保存、删除与设默认均写入审计留痕。
 */
public interface AuditViewService {

    List<AuditViewVO> list();

    /**
     * 新建视图：名称全局唯一，勾选默认时取消其他视图的默认标记。
     */
    AuditViewVO create(AuditViewSaveRequest request);

    void remove(Long id);

    /**
     * 设为默认：默认视图全局唯一，进入页面时可自动还原。
     */
    AuditViewVO markDefault(Long id);
}
