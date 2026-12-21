package cn.com.css.system.service;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.MenuDetailVO;
import cn.com.css.system.dto.MenuImportPreviewVO;
import cn.com.css.system.dto.MenuNode;
import cn.com.css.system.dto.MenuRequest;
import cn.com.css.system.entity.SysMenu;
import cn.com.css.system.entity.SysRole;
import cn.com.css.system.mapper.SysMenuMapper;
import cn.com.css.system.mapper.SysRoleMapper;
import cn.com.css.system.mapper.SysRoleMenuMapper;
import cn.com.css.system.mapper.SysUserRoleMapper;
import cn.com.css.system.service.impl.MenuServiceImpl;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.util.List;

@ExtendWith(MockitoExtension.class)
class MenuServiceTest {

    @Mock
    private SysMenuMapper menuMapper;

    @Mock
    private SysRoleMenuMapper roleMenuMapper;

    @Mock
    private SysRoleMapper roleMapper;

    @Mock
    private SysUserRoleMapper userRoleMapper;

    @Test
    @DisplayName("按父子关系构建菜单树并按排序号升序")
    void shouldBuildSortedMenuTree() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        when(menuMapper.selectByUserId(1L)).thenReturn(List.of(
                menu(30L, 0L, "系统管理", "M", 40),
                menu(10L, 0L, "任务管理", "M", 10),
                menu(12L, 10L, "任务列表", "C", 2),
                menu(11L, 10L, "新建任务", "C", 1),
                menu(41L, 30L, "用户管理", "C", 1)
        ));

        List<MenuNode> roots = service.treeByUser(1L);

        assertThat(roots).extracting(MenuNode::getId).containsExactly(10L, 30L);
        assertThat(roots.get(0).getChildren()).extracting(MenuNode::getName)
                .containsExactly("新建任务", "任务列表");
        assertThat(roots.get(1).getChildren()).extracting(MenuNode::getName)
                .containsExactly("用户管理");
        assertThat(roots.get(0).getType()).isEqualTo("M");
        assertThat(roots.get(0).getChildren().get(0).getPath()).isEqualTo("/task");
    }

    @Test
    @DisplayName("父节点缺失或为空时作为根节点返回")
    void shouldTreatMissingParentAsRoot() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        SysMenu orphan = menu(60L, 999L, "孤儿菜单", "C", 1);
        SysMenu root = menu(70L, null, "根菜单", "M", 2);
        when(menuMapper.selectByUserId(2L)).thenReturn(List.of(orphan, root));

        List<MenuNode> roots = service.treeByUser(2L);

        assertThat(roots).extracting(MenuNode::getId).containsExactly(60L, 70L);
    }

    @Test
    @DisplayName("无菜单时返回空树")
    void shouldReturnEmptyTree() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        when(menuMapper.selectByUserId(3L)).thenReturn(List.of());

        assertThat(service.treeByUser(3L)).isEmpty();
    }

    @Test
    @DisplayName("存在子节点时不允许删除菜单")
    void shouldRejectDeletingMenuWithChildren() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        when(menuMapper.selectById(10L)).thenReturn(menu(10L, 0L, "任务管理", "M", 1));
        when(menuMapper.selectCount(any())).thenReturn(2L);

        assertThatThrownBy(() -> service.delete(10L))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("请先删除该菜单下的子节点");
        verify(roleMenuMapper, never()).deleteByMenuId(anyLong());
        verify(menuMapper, never()).deleteById(anyLong());
    }

    @Test
    @DisplayName("删除叶子菜单时同步清理角色授权")
    void shouldCleanRoleMenusWhenDeletingLeafMenu() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        when(menuMapper.selectById(11L)).thenReturn(menu(11L, 10L, "任务列表", "C", 1));
        when(menuMapper.selectCount(any())).thenReturn(0L);

        service.delete(11L);

        verify(roleMenuMapper).deleteByMenuId(11L);
        verify(menuMapper).deleteById(11L);
    }

    @Test
    @DisplayName("上级菜单不能选择自身或其下级")
    void shouldRejectCyclicParent() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        when(menuMapper.selectById(10L)).thenReturn(menu(10L, 0L, "任务管理", "M", 1));
        when(menuMapper.selectById(11L)).thenReturn(menu(11L, 10L, "任务列表", "C", 1));

        MenuRequest request = new MenuRequest();
        request.setParentId(11L);
        request.setName("任务管理");
        request.setType("M");

        assertThatThrownBy(() -> service.update(10L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("上级菜单不能选择自身或其下级");
    }

    @Test
    @DisplayName("系统管理菜单不允许批量变更状态")
    void shouldRejectBatchStatusForSystemMenu() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        SysMenu root = menu(50L, 0L, "系统管理", "M", 90);
        SysMenu child = menu(52L, 50L, "角色管理", "C", 2);
        when(menuMapper.selectList(any())).thenReturn(List.of(root, child));

        assertThatThrownBy(() -> service.batchStatus(List.of(52L), 0))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("系统内置");
        verify(menuMapper, never()).updateById(any(SysMenu.class));
    }

    @Test
    @DisplayName("权限标识重复时拒绝保存")
    void shouldRejectDuplicatePerm() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        MenuRequest request = new MenuRequest();
        request.setParentId(0L);
        request.setName("重复菜单");
        request.setType("C");
        request.setPath("/system/role-dup");
        request.setComponent("system/role");
        request.setPerm("system:role:list");
        when(menuMapper.selectCount(any())).thenReturn(0L, 1L);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("已被其他菜单使用");
    }

    @Test
    @DisplayName("停用父菜单时级联停用子菜单")
    void shouldCascadeDisableChildren() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        SysMenu parent = menu(30L, 0L, "系统管理", "M", 1);
        parent.setStatus(1);
        SysMenu child = menu(31L, 30L, "角色管理", "C", 1);
        child.setStatus(1);
        when(menuMapper.selectById(30L)).thenReturn(parent);
        when(menuMapper.selectList(any())).thenReturn(List.of(child), List.of());

        MenuRequest request = new MenuRequest();
        request.setParentId(0L);
        request.setName("系统管理");
        request.setType("M");
        request.setPath("/system");
        request.setSort(1);
        request.setVisible(1);
        request.setStatus(0);
        service.update(30L, request);

        verify(menuMapper, times(2)).updateById(any(SysMenu.class));
    }

    @Test
    @DisplayName("菜单详情返回层级路径与引用角色影响面")
    void shouldReturnMenuDetailWithRoleRefs() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        when(menuMapper.selectById(52L)).thenReturn(menu(52L, 50L, "角色管理", "C", 2));
        when(menuMapper.selectById(50L)).thenReturn(menu(50L, 0L, "系统管理", "M", 90));
        when(roleMenuMapper.selectRoleIdsByMenuId(52L)).thenReturn(List.of(1L, 2L));
        SysRole role = new SysRole();
        role.setId(2L);
        role.setName("安全管理员");
        when(roleMapper.selectBatchIds(List.of(1L, 2L))).thenReturn(List.of(role));
        when(userRoleMapper.countUsersByRoleIds(List.of(1L, 2L))).thenReturn(3L);

        MenuDetailVO detail = service.detail(52L);

        assertThat(detail.getParentPath()).isEqualTo("系统管理");
        assertThat(detail.getRoles()).extracting(SysRole::getName).containsExactly("安全管理员");
        assertThat(detail.getUserCount()).isEqualTo(3L);
    }

    @Test
    @DisplayName("角色预览仅保留启用且可见的菜单")
    void shouldPreviewMenusByRole() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        SysMenu root = menu(50L, 0L, "系统管理", "M", 90);
        root.setStatus(1);
        root.setVisible(1);
        SysMenu visible = menu(52L, 50L, "角色管理", "C", 1);
        visible.setStatus(1);
        visible.setVisible(1);
        SysMenu hidden = menu(53L, 50L, "菜单管理", "C", 2);
        hidden.setStatus(1);
        hidden.setVisible(0);
        when(roleMenuMapper.selectMenuIdsByRoleId(2L)).thenReturn(List.of(50L, 52L, 53L));
        when(menuMapper.selectBatchIds(List.of(50L, 52L, 53L)))
                .thenReturn(List.of(root, visible, hidden));

        List<MenuNode> tree = service.previewByRole(2L);

        assertThat(tree).extracting(MenuNode::getName).containsExactly("系统管理");
        assertThat(tree.get(0).getChildren()).extracting(MenuNode::getName).containsExactly("角色管理");
    }

    @Test
    @DisplayName("按钮类型缺少权限标识时拒绝保存")
    void shouldRejectButtonWithoutPerm() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        MenuRequest request = new MenuRequest();
        request.setParentId(0L);
        request.setName("无权限按钮");
        request.setType("B");

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("按钮类型必须填写权限标识");
    }

    @Test
    @DisplayName("同级路由地址重复时拒绝保存")
    void shouldRejectDuplicatePathInSameParent() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        MenuRequest request = new MenuRequest();
        request.setParentId(0L);
        request.setName("重复路由");
        request.setType("C");
        request.setPath("/system/menu");
        request.setComponent("system/menu");
        when(menuMapper.selectCount(any())).thenReturn(1L);

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("同级下已存在相同的路由地址");
    }

    @Test
    @DisplayName("菜单类型缺少组件路径时拒绝保存")
    void shouldRejectMenuWithoutComponent() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        MenuRequest request = new MenuRequest();
        request.setParentId(0L);
        request.setName("无组件菜单");
        request.setType("C");
        request.setPath("/system/none");

        assertThatThrownBy(() -> service.create(request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("菜单类型必须填写组件路径");
    }

    @Test
    @DisplayName("导入预检输出将新增与跳过明细")
    void shouldPreviewImport() {
        MenuService service = new MenuServiceImpl(menuMapper, roleMenuMapper, roleMapper, userRoleMapper);
        String json = "[{\"name\":\"系统管理\",\"type\":\"M\",\"path\":\"/system\","
                + "\"perm\":\"system:root\"},{\"name\":\"角色管理\",\"type\":\"C\","
                + "\"path\":\"/system/role\",\"component\":\"system/role\","
                + "\"perm\":\"system:role:list\"}]";
        MockMultipartFile file = new MockMultipartFile("file", "menus.json", "application/json",
                json.getBytes(StandardCharsets.UTF_8));
        when(menuMapper.selectOne(any())).thenReturn(null);

        MenuImportPreviewVO preview = service.previewImport(file);

        assertThat(preview.getTotal()).isEqualTo(2);
        assertThat(preview.getToCreate()).isEqualTo(2);
        assertThat(preview.getConflict()).isZero();
        assertThat(preview.getDetails()).anyMatch(detail -> detail.contains("将新增：系统管理"));
    }

    private SysMenu menu(Long id, Long parentId, String name, String type, Integer sort) {
        SysMenu menu = new SysMenu();
        menu.setId(id);
        menu.setParentId(parentId);
        menu.setName(name);
        menu.setType(type);
        menu.setPath("/task");
        menu.setComponent("task/list");
        menu.setPerm("task:list");
        menu.setIcon("List");
        menu.setSort(sort);
        return menu;
    }
}
