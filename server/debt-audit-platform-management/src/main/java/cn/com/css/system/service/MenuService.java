package cn.com.css.system.service;

import cn.com.css.system.dto.MenuDetailVO;
import cn.com.css.system.dto.MenuImportPreviewVO;
import cn.com.css.system.dto.MenuImportResultVO;
import cn.com.css.system.dto.MenuNode;
import cn.com.css.system.dto.MenuRequest;

import org.springframework.web.multipart.MultipartFile;

import java.util.List;

public interface MenuService {

    List<MenuNode> treeByUser(Long userId);

    /**
     * 菜单管理页使用：包含隐藏与停用的全部菜单。
     */
    List<MenuNode> treeAll();

    Long create(MenuRequest request);

    void update(Long id, MenuRequest request);

    /**
     * 复制菜单及其全部子节点：副本默认停用、隐藏，权限标识与路由自动加后缀避免冲突。
     */
    Long copy(Long id);

    void delete(Long id);

    void batchDelete(List<Long> ids);

    void batchStatus(List<Long> ids, Integer status);

    /**
     * 菜单详情：补充层级路径、被授权角色与影响账号数，便于删除或停用前评估。
     */
    MenuDetailVO detail(Long id);

    /**
     * 角色视角预览：仅保留启用且可见菜单，与登录后菜单接口的过滤口径一致。
     */
    List<MenuNode> previewByRole(Long roleId);

    /**
     * 导入预检：不落库，输出将新增、已存在跳过与文件内冲突，确认后再执行导入。
     */
    MenuImportPreviewVO previewImport(MultipartFile file);

    String exportJson();

    MenuImportResultVO importJson(MultipartFile file);
}
