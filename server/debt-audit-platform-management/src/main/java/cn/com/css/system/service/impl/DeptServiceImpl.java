package cn.com.css.system.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.DeptOverviewVO;
import cn.com.css.system.dto.DeptRequest;
import cn.com.css.system.dto.DeptSealLogVO;
import cn.com.css.system.entity.SysDept;
import cn.com.css.system.entity.SysDeptSealLog;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysDeptMapper;
import cn.com.css.system.mapper.SysDeptSealLogMapper;
import cn.com.css.system.mapper.SysUserMapper;
import cn.com.css.system.service.DeptService;
import cn.com.css.system.storage.FileStorageService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * {@link DeptService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class DeptServiceImpl implements DeptService {


    private final SysDeptMapper deptMapper;
    private final SysUserMapper userMapper;
    private final SysDeptSealLogMapper sealLogMapper;
    private final FileStorageService storage;

    @Override
    public List<SysDept> list() {
        return deptMapper.selectList(new LambdaQueryWrapper<SysDept>()
                .orderByAsc(SysDept::getSort).orderByAsc(SysDept::getId));
    }

    @Override
    public List<DeptOverviewVO> overview() {
        List<SysDept> depts = list();
        List<DeptOverviewVO> result = new ArrayList<>();
        for (SysDept dept : depts) {
            DeptOverviewVO vo = new DeptOverviewVO();
            vo.setId(dept.getId());
            vo.setParentId(dept.getParentId());
            vo.setName(dept.getName());
            vo.setCode(dept.getCode());
            vo.setDeptType(normalizeType(dept.getDeptType()));
            vo.setLeader(dept.getLeader());
            vo.setSealUrl(dept.getSealUrl());
            vo.setStatus(dept.getStatus());
            vo.setSort(dept.getSort());
            vo.setUserCount(countUsers(List.of(dept.getId())));
            vo.setTotalUserCount(countUsers(subtreeIds(dept.getId(), depts)));
            result.add(vo);
        }
        return result;
    }

    @Transactional
    @Override
    public Long create(DeptRequest request) {
        String name = requireName(request.getName());
        String code = requireCode(request.getCode());
        assertCodeUnique(code, null);
        String type = normalizeType(request.getDeptType());
        Long parentId = request.getParentId() == null ? 0L : request.getParentId();
        SysDept parent = parentId == 0 ? null : requireDept(parentId);
        validateParent(type, parent);

        SysDept dept = new SysDept();
        dept.setParentId(parentId);
        dept.setName(name);
        dept.setCode(code);
        dept.setDeptType(type);
        dept.setLeader(request.getLeader());
        dept.setStatus(1);
        dept.setSort(nextSort(parentId));
        deptMapper.insert(dept);
        return dept.getId();
    }

    @Transactional
    @Override
    public void update(Long id, DeptRequest request) {
        SysDept dept = requireDept(id);
        String name = requireName(request.getName());
        String code = requireCode(request.getCode());
        assertCodeUnique(code, id);
        String type = normalizeType(request.getDeptType());
        Long parentId = request.getParentId() == null ? 0L : request.getParentId();
        if (parentId.equals(id)) {
            throw new BizException("上级不能选择自己");
        }
        SysDept parent = parentId == 0 ? null : requireDept(parentId);
        validateParent(type, parent);
        if (parent != null && subtreeIds(id, list()).contains(parentId)) {
            throw new BizException("上级不能选择自己的下级");
        }
        if (TYPE_DEPT.equals(type) && hasChildren(id)) {
            throw new BizException("该节点已有下级，不能调整为部门");
        }
        if (parentId == 0 && dept.getParentId() != null && dept.getParentId() != 0) {
            throw new BizException("仅顶级机关可作为根节点");
        }

        dept.setParentId(parentId);
        dept.setName(name);
        dept.setCode(code);
        dept.setDeptType(type);
        dept.setLeader(request.getLeader());
        deptMapper.updateById(dept);
    }

    @Transactional
    @Override
    public void changeStatus(Long id, Integer status) {
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("仅支持启用或停用");
        }
        SysDept dept = requireDept(id);
        if (status == 0 && dept.getParentId() != null && dept.getParentId() == 0) {
            throw new BizException("顶级机关不允许停用");
        }
        dept.setStatus(status);
        deptMapper.updateById(dept);
    }

    @Transactional
    @Override
    public void delete(Long id) {
        SysDept dept = requireDept(id);
        if (dept.getParentId() == null || dept.getParentId() == 0) {
            throw new BizException("顶级机关为系统根节点，不可删除");
        }
        if (hasChildren(id)) {
            throw new BizException("该节点下还有下级，请先移除下级");
        }
        if (countUsers(List.of(id)) > 0) {
            throw new BizException("该部门下还有账号，请先调整账号所属部门");
        }
        deptMapper.deleteById(id);
    }

    @Transactional
    @Override
    public String uploadSeal(Long id, MultipartFile file) {
        SysDept dept = requireDept(id);
        String old = dept.getSealUrl();
        String action = StringUtils.hasText(old)
                ? SysDeptSealLog.ACTION_REPLACE : SysDeptSealLog.ACTION_UPLOAD;
        String saved = storage.save(file, "dept-seal");
        dept.setSealUrl(saved);
        deptMapper.updateById(dept);
        if (StringUtils.hasText(old)) {
            storage.delete(old);
        }
        recordSealLog(id, action);
        return saved;
    }

    @Override
    public SealFile readSeal(Long id) {
        SysDept dept = requireDept(id);
        if (!storage.exists(dept.getSealUrl())) {
            throw new BizException("该部门尚未上传印章");
        }
        return new SealFile(storage.resolve(dept.getSealUrl()), dept.getSealUrl());
    }

    @Override
    public List<DeptSealLogVO> listSealLogs(Long id) {
        requireDept(id);
        List<SysDeptSealLog> rows = sealLogMapper.selectList(
                new LambdaQueryWrapper<SysDeptSealLog>()
                        .eq(SysDeptSealLog::getDeptId, id)
                        .orderByDesc(SysDeptSealLog::getId)
                        .last("LIMIT 3"));
        List<DeptSealLogVO> result = new ArrayList<>();
        for (SysDeptSealLog row : rows) {
            DeptSealLogVO vo = new DeptSealLogVO();
            vo.setId(row.getId());
            vo.setDeptId(row.getDeptId());
            vo.setAction(row.getAction());
            vo.setOperatorId(row.getOperatorId());
            vo.setOperatorName(row.getOperatorName());
            vo.setCreateTime(row.getCreateTime());
            result.add(vo);
        }
        return result;
    }

    @Transactional
    @Override
    public void removeSeal(Long id) {
        SysDept dept = requireDept(id);
        String old = dept.getSealUrl();
        if (!StringUtils.hasText(old)) {
            throw new BizException("该部门尚未上传印章");
        }
        dept.setSealUrl(null);
        deptMapper.updateById(dept);
        storage.delete(old);
        recordSealLog(id, SysDeptSealLog.ACTION_REMOVE);
    }

    private void recordSealLog(Long deptId, String action) {
        SysDeptSealLog log = new SysDeptSealLog();
        log.setDeptId(deptId);
        log.setAction(action);
        LoginUser operator = CurrentUserHolder.getOrNull();
        if (operator != null) {
            log.setOperatorId(operator.getUserId());
            log.setOperatorName(operator.getRealName());
        }
        sealLogMapper.insert(log);
    }


    /** 机关下可直接挂部门或下级机关；部门下不再设下级。 */
    private void validateParent(String type, SysDept parent) {
        if (TYPE_DEPT.equals(type)) {
            if (parent == null) {
                throw new BizException("部门必须挂在机关下");
            }
            if (!TYPE_ORG.equals(normalizeType(parent.getDeptType()))) {
                throw new BizException("部门只能挂在机关下");
            }
        }
        if (parent != null && !TYPE_ORG.equals(normalizeType(parent.getDeptType()))) {
            throw new BizException("机关只能挂在机关下");
        }
    }

    private List<Long> subtreeIds(Long rootId, List<SysDept> depts) {
        List<Long> result = new ArrayList<>();
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(rootId);
        result.add(rootId);
        while (!queue.isEmpty()) {
            Long parentId = queue.poll();
            for (SysDept dept : depts) {
                if (parentId.equals(dept.getParentId()) && !result.contains(dept.getId())) {
                    result.add(dept.getId());
                    queue.add(dept.getId());
                }
            }
        }
        return result;
    }

    private long countUsers(List<Long> deptIds) {
        if (deptIds.isEmpty()) {
            return 0;
        }
        Long count = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .in(SysUser::getDeptId, deptIds));
        return count == null ? 0 : count;
    }

    private boolean hasChildren(Long id) {
        Long count = deptMapper.selectCount(new LambdaQueryWrapper<SysDept>()
                .eq(SysDept::getParentId, id));
        return count != null && count > 0;
    }

    private int nextSort(Long parentId) {
        List<SysDept> siblings = deptMapper.selectList(new LambdaQueryWrapper<SysDept>()
                .eq(SysDept::getParentId, parentId));
        return siblings.stream().map(SysDept::getSort).filter(java.util.Objects::nonNull)
                .max(Integer::compareTo).orElse(0) + 1;
    }

    private SysDept requireDept(Long id) {
        SysDept dept = deptMapper.selectById(id);
        if (dept == null) {
            throw new BizException("部门不存在");
        }
        return dept;
    }

    private void assertCodeUnique(String code, Long excludeId) {
        LambdaQueryWrapper<SysDept> wrapper = new LambdaQueryWrapper<SysDept>()
                .eq(SysDept::getCode, code)
                .ne(excludeId != null, SysDept::getId, excludeId);
        Long count = deptMapper.selectCount(wrapper);
        if (count != null && count > 0) {
            throw new BizException("部门编码已存在");
        }
    }

    private String requireName(String name) {
        String value = name == null ? "" : name.trim();
        if (value.isEmpty()) {
            throw new BizException("请填写名称");
        }
        return value;
    }

    private String requireCode(String code) {
        String value = code == null ? "" : code.trim();
        if (value.isEmpty()) {
            throw new BizException("请填写编码");
        }
        return value;
    }

    private String normalizeType(String type) {
        return TYPE_ORG.equalsIgnoreCase(type) ? TYPE_ORG : TYPE_DEPT;
    }
}
