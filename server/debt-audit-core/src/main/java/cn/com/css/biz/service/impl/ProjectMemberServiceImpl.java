package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.ProjectMemberSaveRequest;
import cn.com.css.biz.dto.ProjectMemberVO;
import cn.com.css.biz.entity.BizProjectMember;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizProjectMemberMapper;
import cn.com.css.biz.service.ProjectMemberService;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysUserMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * {@link ProjectMemberService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class ProjectMemberServiceImpl implements ProjectMemberService {

    private final BizProjectMapper projectMapper;
    private final BizProjectMemberMapper memberMapper;
    private final SysUserMapper userMapper;

    @Override
    public List<ProjectMemberVO> list(Long projectId) {
        requireProject(projectId);
        List<BizProjectMember> rows = memberMapper.selectList(new LambdaQueryWrapper<BizProjectMember>()
                .eq(BizProjectMember::getProjectId, projectId)
                .orderByAsc(BizProjectMember::getId));
        if (rows.isEmpty()) {
            return List.of();
        }
        Map<Long, SysUser> users = userMapper.selectBatchIds(
                        rows.stream().map(BizProjectMember::getUserId).toList()).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity()));
        List<ProjectMemberVO> result = new ArrayList<>();
        for (BizProjectMember row : rows) {
            SysUser user = users.get(row.getUserId());
            ProjectMemberVO vo = new ProjectMemberVO();
            vo.setUserId(row.getUserId());
            vo.setUsername(user == null ? "" : user.getUsername());
            vo.setRealName(user == null ? "" : user.getRealName());
            vo.setMemberRole(row.getMemberRole());
            result.add(vo);
        }
        return result;
    }

    @Transactional
    @Override
    public List<ProjectMemberVO> save(Long projectId, ProjectMemberSaveRequest request) {
        requireProject(projectId);
        Map<Long, String> members = new LinkedHashMap<>();
        if (request != null && request.getMembers() != null) {
            for (ProjectMemberSaveRequest.Item item : request.getMembers()) {
                if (item == null || item.getUserId() == null) {
                    continue;
                }
                String role = normalizeRole(item.getMemberRole());
                // 同一账号重复提交时保留首次出现的角色，避免后项静默覆盖负责人
                members.putIfAbsent(item.getUserId(), role);
            }
        }
        if (!members.isEmpty()) {
            List<SysUser> users = userMapper.selectBatchIds(members.keySet());
            if (users.size() != members.size()) {
                throw new BizException("存在无效的成员账号，请刷新后重试");
            }
        }
        memberMapper.delete(new LambdaQueryWrapper<BizProjectMember>()
                .eq(BizProjectMember::getProjectId, projectId));
        LocalDateTime now = LocalDateTime.now();
        for (Map.Entry<Long, String> entry : members.entrySet()) {
            BizProjectMember row = new BizProjectMember();
            row.setProjectId(projectId);
            row.setUserId(entry.getKey());
            row.setMemberRole(entry.getValue());
            row.setCreateTime(now);
            memberMapper.insert(row);
        }
        return list(projectId);
    }

    @Override
    public List<ProjectMemberVO> candidates(String keyword) {
        LambdaQueryWrapper<SysUser> query = new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getStatus, 1)
                .orderByAsc(SysUser::getId);
        if (keyword != null && !keyword.isBlank()) {
            String value = keyword.trim();
            query.and(wrapper -> wrapper.like(SysUser::getUsername, value).or().like(SysUser::getRealName, value));
        }
        List<ProjectMemberVO> result = new ArrayList<>();
        for (SysUser user : userMapper.selectList(query).stream().limit(50).toList()) {
            ProjectMemberVO vo = new ProjectMemberVO();
            vo.setUserId(user.getId());
            vo.setUsername(user.getUsername());
            vo.setRealName(user.getRealName());
            result.add(vo);
        }
        return result;
    }

    private String normalizeRole(String role) {
        if (role == null || role.isBlank()) {
            return BizProjectMember.ROLE_HANDLER;
        }
        String value = role.trim().toUpperCase();
        if (!BizProjectMember.ROLE_OWNER.equals(value) && !BizProjectMember.ROLE_HANDLER.equals(value)) {
            throw new BizException("成员角色仅支持 OWNER 或 HANDLER");
        }
        return value;
    }

    private void requireProject(Long projectId) {
        if (projectId == null || projectMapper.selectById(projectId) == null) {
            throw new BizException("项目不存在");
        }
    }
}
