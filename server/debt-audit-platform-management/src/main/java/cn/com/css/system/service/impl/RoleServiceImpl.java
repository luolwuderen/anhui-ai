package cn.com.css.system.service.impl;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.RoleAuthorizationRequest;
import cn.com.css.system.dto.RoleAuthorizationVO;
import cn.com.css.system.dto.RoleDetailVO;
import cn.com.css.system.dto.RoleExportItem;
import cn.com.css.system.dto.RoleImportResultVO;
import cn.com.css.system.dto.RoleRequest;
import cn.com.css.system.dto.UserVO;
import cn.com.css.system.entity.SysGrantLog;
import cn.com.css.system.entity.SysRole;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysGrantLogMapper;
import cn.com.css.system.mapper.SysRoleMapper;
import cn.com.css.system.mapper.SysRoleMenuMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.mapper.SysUserRoleMapper;
import cn.com.css.system.service.RoleService;
import cn.com.css.system.service.UserService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class RoleServiceImpl implements RoleService {

    private static final int PROTECTED = 1;
    private static final int STATUS_PENDING = 9;
    private static final int MAX_IMPORT = 200;
    private static final Set<String> DATA_SCOPES = Set.of("ALL", "DEPT", "DEPT_AND_CHILD", "SELF");
    private static final ObjectMapper JSON = new ObjectMapper();

    private final SysRoleMapper roleMapper;
    private final SysUserMapper userMapper;
    private final SysUserRoleMapper userRoleMapper;
    private final SysRoleMenuMapper roleMenuMapper;
    private final SysGrantLogMapper grantLogMapper;
    private final UserService userService;

    @Override
    public List<SysRole> list(boolean all) {
        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<SysRole>()
                .orderByDesc(SysRole::getProtectedFlag)
                .orderByAsc(SysRole::getId);
        if (!all) {
            wrapper.eq(SysRole::getStatus, 1);
        }
        return roleMapper.selectList(wrapper);
    }

    @Override
    public PageResult<SysRole> page(PageQuery query, String keyword, Integer status) {
        LambdaQueryWrapper<SysRole> wrapper = new LambdaQueryWrapper<SysRole>()
                .and(StringUtils.hasText(keyword), w -> w.like(SysRole::getCode, keyword)
                        .or().like(SysRole::getName, keyword))
                .eq(status != null, SysRole::getStatus, status)
                .orderByDesc(SysRole::getProtectedFlag)
                .orderByAsc(SysRole::getId);
        IPage<SysRole> page = roleMapper.selectPage(
                new Page<>(query.safePageNum(), query.safePageSize()), wrapper);
        return PageResult.of(page.getTotal(), page.getRecords());
    }

    @Override
    public PageResult<UserVO> pageMembers(Long roleId, PageQuery query, String keyword) {
        requireRole(roleId);
        IPage<UserVO> page = userMapper.selectUserPageByRole(
                new Page<>(query.safePageNum(), query.safePageSize()), roleId, keyword);
        return PageResult.of(page.getTotal(), page.getRecords());
    }

    @Transactional
    @Override
    public void removeMember(Long roleId, Long userId) {
        SysRole role = requireRole(roleId);
        if (Integer.valueOf(PROTECTED).equals(role.getProtectedFlag())) {
            throw new BizException("三员角色成员由系统内置，不可调整");
        }
        if (userRoleMapper.countByRoleAndUser(roleId, userId) == 0) {
            throw new BizException("该用户不属于此角色");
        }
        userRoleMapper.deleteByRoleAndUser(roleId, userId);
        // 用户失去全部角色后回到待授权状态，避免无法登录却显示启用
        if (userRoleMapper.countByUserId(userId) == 0) {
            SysUser update = new SysUser();
            update.setId(userId);
            update.setStatus(STATUS_PENDING);
            update.setUpdateTime(LocalDateTime.now());
            userMapper.updateById(update);
        }
    }

    @Override
    public PageResult<UserVO> pageCandidates(Long roleId, PageQuery query, String keyword) {
        requireRole(roleId);
        IPage<UserVO> page = userMapper.selectCandidatePage(
                new Page<>(query.safePageNum(), query.safePageSize()), roleId, keyword);
        return PageResult.of(page.getTotal(), page.getRecords());
    }

    @Transactional
    @Override
    public void addMember(Long roleId, Long userId) {
        SysRole role = requireRole(roleId);
        if (Integer.valueOf(PROTECTED).equals(role.getProtectedFlag())) {
            throw new BizException("三员角色成员由系统内置，不可调整");
        }
        if (userMapper.selectById(userId) == null) {
            throw new BizException("用户不存在");
        }
        if (userRoleMapper.countByRoleAndUser(roleId, userId) > 0) {
            throw new BizException("该用户已在此角色中");
        }
        userService.grantRole(userId, roleId);
    }

    @Transactional
    @Override
    public void batchStatus(List<Long> ids, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("仅支持批量启用或停用");
        }
        if (ids == null || ids.isEmpty()) {
            throw new BizException("请先选择角色");
        }
        List<SysRole> roles = roleMapper.selectBatchIds(ids);
        if (roles.size() != new HashSet<>(ids).size()) {
            throw new BizException("部分角色不存在，请刷新后重试");
        }
        boolean hasProtected = roles.stream()
                .anyMatch(role -> Integer.valueOf(PROTECTED).equals(role.getProtectedFlag()));
        if (hasProtected) {
            throw new BizException("所选角色包含三员角色，请取消勾选后重试");
        }
        for (SysRole role : roles) {
            role.setStatus(status);
            roleMapper.updateById(role);
        }
    }

    @Override
    public RoleDetailVO detail(Long roleId) {
        SysRole role = requireRole(roleId);
        RoleDetailVO detail = new RoleDetailVO();
        detail.setRole(role);
        detail.setMemberCount(userRoleMapper.countByRoleId(roleId));
        detail.setMenuCount(roleMenuMapper.selectMenuIdsByRoleId(roleId).size());
        detail.setGrants(grantLogMapper.selectList(new LambdaQueryWrapper<SysGrantLog>()
                .eq(SysGrantLog::getRoleId, roleId)
                .orderByDesc(SysGrantLog::getId)
                .last("limit 10")));
        return detail;
    }

    @Override
    public String exportJson() {
        List<RoleExportItem> items = roleMapper.selectList(new LambdaQueryWrapper<SysRole>()
                        .orderByAsc(SysRole::getId))
                .stream().map(role -> {
                    RoleExportItem item = new RoleExportItem();
                    item.setCode(role.getCode());
                    item.setName(role.getName());
                    item.setDataScope(role.getDataScope());
                    item.setStatus(role.getStatus());
                    item.setRemark(role.getRemark());
                    item.setMenuIds(roleMenuMapper.selectMenuIdsByRoleId(role.getId()));
                    return item;
                }).toList();
        try {
            return JSON.writerWithDefaultPrettyPrinter().writeValueAsString(items);
        } catch (Exception e) {
            throw new BizException("角色配置导出失败");
        }
    }

    @Transactional
    @Override
    public RoleImportResultVO importJson(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("请上传角色配置文件");
        }
        List<RoleExportItem> items;
        try {
            items = JSON.readValue(file.getBytes(), new TypeReference<List<RoleExportItem>>() {
            });
        } catch (Exception e) {
            throw new BizException("配置文件解析失败，请使用导出的 JSON 文件");
        }
        if (items == null || items.isEmpty()) {
            throw new BizException("文件中没有角色数据");
        }
        if (items.size() > MAX_IMPORT) {
            throw new BizException("单次最多导入 " + MAX_IMPORT + " 个角色");
        }

        RoleImportResultVO result = new RoleImportResultVO();
        for (int i = 0; i < items.size(); i++) {
            RoleExportItem item = items.get(i);
            int lineNo = i + 1;
            if (!StringUtils.hasText(item.getCode()) || !StringUtils.hasText(item.getName())) {
                result.getErrors().add("第 " + lineNo + " 项：角色编码与名称不能为空");
                continue;
            }
            String code = item.getCode().trim();
            Long exists = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>()
                    .eq(SysRole::getCode, code));
            if (exists != null && exists > 0) {
                result.setSkipped(result.getSkipped() + 1);
                continue;
            }
            RoleRequest request = new RoleRequest();
            request.setCode(code);
            request.setName(item.getName().trim());
            request.setDataScope(DATA_SCOPES.contains(item.getDataScope()) ? item.getDataScope() : "DEPT");
            request.setStatus(item.getStatus() == null ? 1 : item.getStatus());
            request.setRemark(item.getRemark());
            Long roleId = create(request);
            if (item.getMenuIds() != null) {
                item.getMenuIds().stream().filter(java.util.Objects::nonNull).distinct()
                        .forEach(menuId -> roleMenuMapper.insertOne(roleId, menuId));
            }
            result.setImported(result.getImported() + 1);
        }
        return result;
    }

    @Transactional
    @Override
    public Long create(RoleRequest request) {
        checkCodeUnique(request.getCode(), null);
        SysRole role = new SysRole();
        role.setCode(request.getCode().trim());
        role.setName(request.getName().trim());
        role.setDataScope(StringUtils.hasText(request.getDataScope()) ? request.getDataScope() : "DEPT");
        role.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        role.setRemark(request.getRemark());
        role.setProtectedFlag(0);
        roleMapper.insert(role);
        return role.getId();
    }

    @Transactional
    @Override
    public void update(Long id, RoleRequest request) {
        SysRole role = requireRole(id);
        if (Integer.valueOf(PROTECTED).equals(role.getProtectedFlag())) {
            // 三员角色编码、状态与数据范围由系统内置，仅允许调整名称与备注
            role.setName(request.getName().trim());
            role.setRemark(request.getRemark());
            roleMapper.updateById(role);
            return;
        }
        checkCodeUnique(request.getCode(), id);
        role.setCode(request.getCode().trim());
        role.setName(request.getName().trim());
        role.setDataScope(StringUtils.hasText(request.getDataScope()) ? request.getDataScope() : role.getDataScope());
        role.setStatus(request.getStatus() == null ? role.getStatus() : request.getStatus());
        role.setRemark(request.getRemark());
        roleMapper.updateById(role);
    }

    @Transactional
    @Override
    public void delete(Long id) {
        SysRole role = requireRole(id);
        if (Integer.valueOf(PROTECTED).equals(role.getProtectedFlag())) {
            throw new BizException("三员角色不可删除");
        }
        if (userRoleMapper.countByRoleId(id) > 0) {
            throw new BizException("该角色已分配给用户，请先解除授权");
        }
        roleMenuMapper.deleteByRoleId(id);
        roleMapper.deleteById(id);
    }

    @Override
    public List<Long> menuIds(Long roleId) {
        requireRole(roleId);
        return roleMenuMapper.selectMenuIdsByRoleId(roleId);
    }

    @Override
    public RoleAuthorizationVO authorization(Long roleId) {
        SysRole role = requireRole(roleId);
        RoleAuthorizationVO vo = new RoleAuthorizationVO();
        vo.setRoleId(role.getId());
        vo.setCode(role.getCode());
        vo.setName(role.getName());
        vo.setDataScope(role.getDataScope());
        vo.setStatus(role.getStatus());
        vo.setProtectedFlag(role.getProtectedFlag());
        vo.setMaskProjectAmount(role.getMaskProjectAmount());
        vo.setMaskPhone(role.getMaskPhone());
        vo.setMenuIds(roleMenuMapper.selectMenuIdsByRoleId(roleId));
        return vo;
    }

    @Transactional
    @Override
    public void saveAuthorization(Long roleId, RoleAuthorizationRequest request) {
        SysRole role = requireRole(roleId);
        if (Integer.valueOf(PROTECTED).equals(role.getProtectedFlag())) {
            throw new BizException("三员角色权限由系统内置，不可调整");
        }
        if (StringUtils.hasText(request.getDataScope())) {
            if (!DATA_SCOPES.contains(request.getDataScope())) {
                throw new BizException("数据范围不合法");
            }
            role.setDataScope(request.getDataScope());
        }
        role.setMaskProjectAmount(Integer.valueOf(1).equals(request.getMaskProjectAmount()) ? 1 : 0);
        role.setMaskPhone(Integer.valueOf(1).equals(request.getMaskPhone()) ? 1 : 0);
        roleMapper.updateById(role);
        saveMenus(roleId, request.getMenuIds());
    }

    @Transactional
    @Override
    public void saveMenus(Long roleId, List<Long> menuIds) {
        SysRole role = requireRole(roleId);
        if (Integer.valueOf(PROTECTED).equals(role.getProtectedFlag())) {
            throw new BizException("三员角色权限由系统内置，不可调整");
        }
        roleMenuMapper.deleteByRoleId(roleId);
        if (menuIds == null) {
            return;
        }
        menuIds.stream().filter(java.util.Objects::nonNull).distinct()
                .forEach(menuId -> roleMenuMapper.insertOne(roleId, menuId));
    }

    private SysRole requireRole(Long id) {
        SysRole role = roleMapper.selectById(id);
        if (role == null) {
            throw new BizException("角色不存在");
        }
        return role;
    }

    private void checkCodeUnique(String code, Long excludeId) {
        Long count = roleMapper.selectCount(new LambdaQueryWrapper<SysRole>()
                .eq(SysRole::getCode, code.trim())
                .ne(excludeId != null, SysRole::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException("角色编码已存在");
        }
    }
}
