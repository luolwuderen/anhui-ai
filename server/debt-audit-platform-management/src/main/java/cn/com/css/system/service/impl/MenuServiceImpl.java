package cn.com.css.system.service.impl;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.MenuDetailVO;
import cn.com.css.system.dto.MenuImportPreviewVO;
import cn.com.css.system.dto.MenuImportResultVO;
import cn.com.css.system.dto.MenuNode;
import cn.com.css.system.dto.MenuRequest;
import cn.com.css.system.entity.SysMenu;
import cn.com.css.system.entity.SysRole;
import cn.com.css.system.mapper.SysMenuMapper;
import cn.com.css.system.mapper.SysRoleMapper;
import cn.com.css.system.mapper.SysRoleMenuMapper;
import cn.com.css.system.mapper.SysUserRoleMapper;
import cn.com.css.system.service.MenuService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class MenuServiceImpl implements MenuService {

    private static final long SYSTEM_ROOT_ID = 50L;
    private static final int MAX_IMPORT = 1000;
    private static final int MAX_PREVIEW_DETAILS = 100;
    private static final Pattern PERM_PATTERN =
            Pattern.compile("^[a-zA-Z][a-zA-Z0-9]*(:[a-zA-Z0-9-]+)+$");
    private static final Pattern PATH_PATTERN =
            Pattern.compile("^/[A-Za-z0-9_\\-/{}.]*$");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final SysMenuMapper menuMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysRoleMapper roleMapper;
    private final SysUserRoleMapper userRoleMapper;

    @Override
    public List<MenuNode> treeByUser(Long userId) {
        return buildTree(menuMapper.selectByUserId(userId));
    }

    @Override
    public List<MenuNode> treeAll() {
        return buildTree(menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .orderByAsc(SysMenu::getSort).orderByAsc(SysMenu::getId)));
    }

    @Transactional
    @Override
    public Long create(MenuRequest request) {
        checkParent(request.getParentId(), null);
        checkRules(request, null);
        validatePermUnique(request.getPerm(), null);
        SysMenu menu = new SysMenu();
        apply(menu, request);
        menuMapper.insert(menu);
        return menu.getId();
    }

    @Transactional
    @Override
    public void update(Long id, MenuRequest request) {
        SysMenu menu = requireMenu(id);
        checkParent(request.getParentId(), id);
        checkRules(request, id);
        validatePermUnique(request.getPerm(), id);
        apply(menu, request);
        menuMapper.updateById(menu);
        if (Integer.valueOf(0).equals(menu.getStatus())) {
            cascadeDisable(id);
        }
    }

    @Transactional
    @Override
    public Long copy(Long id) {
        SysMenu source = requireMenu(id);
        return copyNode(source, 0L, true);
    }

    private Long copyNode(SysMenu source, Long parentId, boolean root) {
        SysMenu node = new SysMenu();
        node.setParentId(parentId);
        node.setName(root ? source.getName() + "（副本）" : source.getName());
        node.setType(source.getType());
        node.setPath(root && StringUtils.hasText(source.getPath())
                ? uniquePath(source.getPath() + "-copy") : source.getPath());
        node.setComponent(source.getComponent());
        node.setPerm(uniquePerm(source.getPerm()));
        node.setIcon(source.getIcon());
        node.setSort(source.getSort());
        node.setVisible(0);
        node.setStatus(0);
        menuMapper.insert(node);
        List<SysMenu> children = menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .eq(SysMenu::getParentId, source.getId())
                .orderByAsc(SysMenu::getSort).orderByAsc(SysMenu::getId));
        children.forEach(child -> copyNode(child, node.getId(), false));
        return node.getId();
    }

    @Transactional
    @Override
    public void delete(Long id) {
        requireMenu(id);
        Long children = menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>()
                .eq(SysMenu::getParentId, id));
        if (children != null && children > 0) {
            throw new BizException("请先删除该菜单下的子节点");
        }
        roleMenuMapper.deleteByMenuId(id);
        menuMapper.deleteById(id);
    }

    @Transactional
    @Override
    public void batchDelete(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new BizException("请先选择菜单");
        }
        List<SysMenu> menus = menuMapper.selectBatchIds(ids);
        if (menus.size() != new java.util.HashSet<>(ids).size()) {
            throw new BizException("部分菜单不存在，请刷新后重试");
        }
        for (SysMenu menu : menus) {
            Long children = menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>()
                    .eq(SysMenu::getParentId, menu.getId()));
            if (children != null && children > 0) {
                throw new BizException("菜单「" + menu.getName() + "」存在子节点，请先删除子节点");
            }
        }
        List<SysMenu> all = menuMapper.selectList(new LambdaQueryWrapper<>());
        Map<Long, Long> parents = new HashMap<>();
        all.forEach(menu -> parents.put(menu.getId(), menu.getParentId()));
        for (Long id : ids) {
            Long cursor = id;
            while (cursor != null && cursor != 0L) {
                if (cursor == SYSTEM_ROOT_ID) {
                    throw new BizException("系统管理菜单为系统内置，不允许批量删除");
                }
                cursor = parents.get(cursor);
            }
        }
        ids.forEach(roleMenuMapper::deleteByMenuId);
        menuMapper.deleteBatchIds(ids);
    }

    @Transactional
    @Override
    public void batchStatus(List<Long> ids, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("仅支持批量启用或停用");
        }
        if (ids == null || ids.isEmpty()) {
            throw new BizException("请先选择菜单");
        }
        Map<Long, Long> parents = new HashMap<>();
        List<SysMenu> menus = menuMapper.selectList(new LambdaQueryWrapper<>());
        menus.forEach(menu -> parents.put(menu.getId(), menu.getParentId()));
        for (Long id : ids) {
            if (!parents.containsKey(id)) {
                throw new BizException("部分菜单不存在，请刷新后重试");
            }
            Long cursor = id;
            while (cursor != null && cursor != 0L) {
                if (cursor == SYSTEM_ROOT_ID) {
                    throw new BizException("系统管理菜单为系统内置，不允许批量变更状态");
                }
                cursor = parents.get(cursor);
            }
        }
        for (Long id : ids) {
            SysMenu update = new SysMenu();
            update.setId(id);
            update.setStatus(status);
            menuMapper.updateById(update);
            if (status == 0) {
                cascadeDisable(id);
            }
        }
    }

    private void validatePermUnique(String perm, Long excludeId) {
        if (!StringUtils.hasText(perm)) {
            return;
        }
        LambdaQueryWrapper<SysMenu> wrapper = new LambdaQueryWrapper<SysMenu>()
                .eq(SysMenu::getPerm, perm.trim());
        if (excludeId != null) {
            wrapper.ne(SysMenu::getId, excludeId);
        }
        Long count = menuMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BizException("权限标识 " + perm.trim() + " 已被其他菜单使用");
        }
    }

    private void cascadeDisable(Long parentId) {
        List<SysMenu> children = menuMapper.selectList(new LambdaQueryWrapper<SysMenu>()
                .eq(SysMenu::getParentId, parentId));
        for (SysMenu child : children) {
            if (!Integer.valueOf(0).equals(child.getStatus())) {
                SysMenu update = new SysMenu();
                update.setId(child.getId());
                update.setStatus(0);
                menuMapper.updateById(update);
            }
            cascadeDisable(child.getId());
        }
    }

    private String uniquePerm(String perm) {
        if (!StringUtils.hasText(perm)) {
            return perm;
        }
        String base = perm.trim() + ":copy";
        String candidate = base;
        int index = 2;
        while (menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>()
                .eq(SysMenu::getPerm, candidate)) > 0) {
            candidate = base + index;
            index++;
        }
        return candidate;
    }

    private String uniquePath(String path) {
        String candidate = path;
        int index = 2;
        while (menuMapper.selectCount(new LambdaQueryWrapper<SysMenu>()
                .eq(SysMenu::getPath, candidate)) > 0) {
            candidate = path + index;
            index++;
        }
        return candidate;
    }

    @Override
    public MenuDetailVO detail(Long id) {
        SysMenu menu = requireMenu(id);
        MenuDetailVO detail = new MenuDetailVO();
        detail.setId(menu.getId());
        detail.setParentId(menu.getParentId());
        detail.setName(menu.getName());
        detail.setType(menu.getType());
        detail.setPath(menu.getPath());
        detail.setComponent(menu.getComponent());
        detail.setPerm(menu.getPerm());
        detail.setIcon(menu.getIcon());
        detail.setSort(menu.getSort());
        detail.setVisible(menu.getVisible());
        detail.setStatus(menu.getStatus());
        detail.setParentPath(ancestorPath(menu));
        List<Long> roleIds = roleMenuMapper.selectRoleIdsByMenuId(id);
        if (!roleIds.isEmpty()) {
            detail.setRoles(roleMapper.selectBatchIds(roleIds));
            detail.setUserCount(userRoleMapper.countUsersByRoleIds(roleIds));
        }
        return detail;
    }

    @Override
    public List<MenuNode> previewByRole(Long roleId) {
        if (roleId == null) {
            throw new BizException("请先选择角色");
        }
        List<Long> menuIds = roleMenuMapper.selectMenuIdsByRoleId(roleId);
        if (menuIds.isEmpty()) {
            return new ArrayList<>();
        }
        List<SysMenu> menus = menuMapper.selectBatchIds(menuIds).stream()
                .filter(menu -> Integer.valueOf(1).equals(menu.getStatus())
                        && Integer.valueOf(1).equals(menu.getVisible()))
                .toList();
        return buildTree(menus);
    }

    @Override
    public MenuImportPreviewVO previewImport(MultipartFile file) {
        List<MenuNode> nodes = readImportNodes(file);
        MenuImportPreviewVO preview = new MenuImportPreviewVO();
        preview.setTotal(countNodes(nodes));
        Set<String> perms = new HashSet<>();
        Set<String> paths = new HashSet<>();
        for (MenuNode node : nodes) {
            previewNode(node, 0L, preview, perms, paths);
        }
        return preview;
    }

    private void previewNode(MenuNode node, Long parentId, MenuImportPreviewVO preview,
                             Set<String> perms, Set<String> paths) {
        Long nodeId = parentId;
        if (!StringUtils.hasText(node.getName())) {
            addDetail(preview, "存在菜单名称为空的节点，将跳过");
        } else {
            String perm = StringUtils.hasText(node.getPerm()) ? node.getPerm().trim() : null;
            String path = StringUtils.hasText(node.getPath()) ? node.getPath().trim() : null;
            String conflict = null;
            if (perm != null && !perms.add(perm)) {
                conflict = "文件内权限标识重复：" + perm;
            } else if (path != null && !paths.add(parentId + "|" + path)) {
                conflict = "文件内同级路由地址重复：" + path;
            }
            if (conflict != null) {
                preview.setConflict(preview.getConflict() + 1);
                addDetail(preview, conflict + "（" + node.getName() + "）");
            } else if (findExisting(node, parentId) != null) {
                preview.setSkipped(preview.getSkipped() + 1);
                addDetail(preview, "已存在将跳过：" + node.getName());
            } else {
                preview.setToCreate(preview.getToCreate() + 1);
                addDetail(preview, "将新增：" + node.getName());
            }
        }
        if (node.getChildren() != null) {
            for (MenuNode child : node.getChildren()) {
                previewNode(child, nodeId, preview, perms, paths);
            }
        }
    }

    private void addDetail(MenuImportPreviewVO preview, String message) {
        if (preview.getDetails().size() < MAX_PREVIEW_DETAILS) {
            preview.getDetails().add(message);
        }
    }

    private String ancestorPath(SysMenu menu) {
        List<String> names = new ArrayList<>();
        Long cursor = menu.getParentId();
        int guard = 0;
        while (cursor != null && cursor != 0L && guard++ < 20) {
            SysMenu parent = menuMapper.selectById(cursor);
            if (parent == null) {
                break;
            }
            names.add(0, parent.getName());
            cursor = parent.getParentId();
        }
        return String.join(" / ", names);
    }

    /**
     * 表单规则：按钮必须有权限标识；目录与菜单必须有路由地址且同级唯一；仅菜单填写组件路径。
     */
    private void checkRules(MenuRequest request, Long selfId) {
        String type = request.getType();
        if ("B".equals(type)) {
            if (!StringUtils.hasText(request.getPerm())) {
                throw new BizException("按钮类型必须填写权限标识");
            }
        } else {
            if (!StringUtils.hasText(request.getPath())) {
                throw new BizException("目录与菜单类型必须填写路由地址");
            }
            if (!PATH_PATTERN.matcher(request.getPath().trim()).matches()) {
                throw new BizException("路由地址需以 / 开头，且只能包含字母、数字、下划线、短横线与斜杠");
            }
            if ("M".equals(type) && StringUtils.hasText(request.getComponent())) {
                throw new BizException("目录类型无需填写组件路径");
            }
            if ("C".equals(type) && !StringUtils.hasText(request.getComponent())) {
                throw new BizException("菜单类型必须填写组件路径");
            }
            validatePathUnique(request.getPath(), request.getParentId(), selfId);
        }
        if (StringUtils.hasText(request.getPerm())
                && !PERM_PATTERN.matcher(request.getPerm().trim()).matches()) {
            throw new BizException("权限标识格式应为 domain:module:action，例如 system:menu:list");
        }
    }

    private void validatePathUnique(String path, Long parentId, Long selfId) {
        LambdaQueryWrapper<SysMenu> wrapper = new LambdaQueryWrapper<SysMenu>()
                .eq(SysMenu::getPath, path.trim())
                .eq(SysMenu::getParentId, parentId == null ? 0L : parentId);
        if (selfId != null) {
            wrapper.ne(SysMenu::getId, selfId);
        }
        Long count = menuMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BizException("同级下已存在相同的路由地址：" + path.trim());
        }
    }

    @Override
    public String exportJson() {
        try {
            return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(treeAll());
        } catch (Exception e) {
            throw new BizException("菜单配置导出失败");
        }
    }

    @Transactional
    @Override
    public MenuImportResultVO importJson(MultipartFile file) {
        List<MenuNode> nodes = readImportNodes(file);
        MenuImportResultVO result = new MenuImportResultVO();
        for (MenuNode node : nodes) {
            importNode(node, 0L, result);
        }
        return result;
    }

    private List<MenuNode> readImportNodes(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请上传菜单配置文件");
        }
        List<MenuNode> nodes;
        try {
            nodes = JSON.readValue(file.getBytes(), new TypeReference<List<MenuNode>>() {
            });
        } catch (Exception e) {
            throw new BizException("配置文件解析失败，请使用导出的 JSON 文件");
        }
        if (nodes == null || nodes.isEmpty()) {
            throw new BizException("文件中没有菜单数据");
        }
        if (countNodes(nodes) > MAX_IMPORT) {
            throw new BizException("单次最多导入 " + MAX_IMPORT + " 个菜单节点");
        }
        return nodes;
    }

    private void importNode(MenuNode node, Long parentId, MenuImportResultVO result) {
        Long nodeId = parentId;
        if (!StringUtils.hasText(node.getName())) {
            result.getErrors().add("菜单名称为空的节点已跳过");
        } else {
            Long existing = findExisting(node, parentId);
            if (existing != null) {
                result.setSkipped(result.getSkipped() + 1);
                nodeId = existing;
            } else {
                SysMenu menu = new SysMenu();
                MenuRequest request = new MenuRequest();
                request.setParentId(parentId);
                request.setName(node.getName().trim());
                request.setType(StringUtils.hasText(node.getType()) ? node.getType() : "C");
                request.setPath(node.getPath());
                request.setComponent(node.getComponent());
                request.setPerm(node.getPerm());
                request.setIcon(node.getIcon());
                request.setSort(node.getSort());
                request.setVisible(node.getVisible());
                request.setStatus(node.getStatus());
                apply(menu, request);
                menuMapper.insert(menu);
                nodeId = menu.getId();
                result.setImported(result.getImported() + 1);
            }
        }
        if (node.getChildren() != null) {
            for (MenuNode child : node.getChildren()) {
                importNode(child, nodeId, result);
            }
        }
    }

    private Long findExisting(MenuNode node, Long parentId) {
        LambdaQueryWrapper<SysMenu> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(node.getPerm())) {
            wrapper.eq(SysMenu::getPerm, node.getPerm().trim());
        } else {
            wrapper.eq(SysMenu::getParentId, parentId)
                    .eq(SysMenu::getName, node.getName().trim())
                    .eq(SysMenu::getType, StringUtils.hasText(node.getType()) ? node.getType() : "C");
        }
        SysMenu existing = menuMapper.selectOne(wrapper.last("limit 1"));
        return existing == null ? null : existing.getId();
    }

    private int countNodes(List<MenuNode> nodes) {
        int count = 0;
        for (MenuNode node : nodes) {
            count++;
            if (node.getChildren() != null) {
                count += countNodes(node.getChildren());
            }
        }
        return count;
    }

    private void apply(SysMenu menu, MenuRequest request) {
        menu.setParentId(request.getParentId() == null ? 0L : request.getParentId());
        menu.setName(request.getName().trim());
        menu.setType(request.getType());
        menu.setPath(request.getPath());
        menu.setComponent(request.getComponent());
        menu.setPerm(request.getPerm());
        menu.setIcon(request.getIcon());
        menu.setSort(request.getSort() == null ? 0 : request.getSort());
        menu.setVisible(request.getVisible() == null ? 1 : request.getVisible());
        menu.setStatus(request.getStatus() == null ? 1 : request.getStatus());
    }

    private SysMenu requireMenu(Long id) {
        SysMenu menu = menuMapper.selectById(id);
        if (menu == null) {
            throw new BizException("菜单不存在");
        }
        return menu;
    }

    private void checkParent(Long parentId, Long selfId) {
        Long current = parentId == null ? 0L : parentId;
        if (current == 0L) {
            return;
        }
        while (current != null && current != 0L) {
            if (current.equals(selfId)) {
                throw new BizException("上级菜单不能选择自身或其下级");
            }
            SysMenu parent = menuMapper.selectById(current);
            if (parent == null) {
                throw new BizException("上级菜单不存在");
            }
            current = parent.getParentId();
        }
    }

    private List<MenuNode> buildTree(List<SysMenu> menus) {
        List<MenuNode> nodes = new ArrayList<>();
        for (SysMenu menu : menus) {
            MenuNode node = new MenuNode();
            node.setId(menu.getId());
            node.setParentId(menu.getParentId());
            node.setName(menu.getName());
            node.setType(menu.getType());
            node.setPath(menu.getPath());
            node.setComponent(menu.getComponent());
            node.setPerm(menu.getPerm());
            node.setIcon(menu.getIcon());
            node.setSort(menu.getSort());
            node.setVisible(menu.getVisible());
            node.setStatus(menu.getStatus());
            nodes.add(node);
        }
        Map<Long, MenuNode> index = new HashMap<>();
        for (MenuNode node : nodes) {
            index.put(node.getId(), node);
        }
        List<MenuNode> roots = new ArrayList<>();
        for (MenuNode node : nodes) {
            MenuNode parent = node.getParentId() == null ? null : index.get(node.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        sort(roots);
        return roots;
    }

    private void sort(List<MenuNode> nodes) {
        nodes.sort(Comparator.comparing(n -> n.getSort() == null ? 0 : n.getSort()));
        for (MenuNode node : nodes) {
            sort(node.getChildren());
        }
    }
}
