package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectMemberSaveRequest;
import cn.com.css.biz.dto.ProjectMemberVO;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.entity.BizProjectMember;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.mapper.BizProjectMemberMapper;
import cn.com.css.biz.service.impl.ProjectMemberServiceImpl;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysUser;
import cn.com.css.system.mapper.SysUserMapper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class ProjectMemberServiceTest {

    @Mock
    private BizProjectMapper projectMapper;
    @Mock
    private BizProjectMemberMapper memberMapper;
    @Mock
    private SysUserMapper userMapper;

    private ProjectMemberService service;

    @BeforeEach
    void setUp() {
        service = new ProjectMemberServiceImpl(projectMapper, memberMapper, userMapper);
        lenient().when(projectMapper.selectById(1L)).thenReturn(new BizProject());
    }

    @Test
    @DisplayName("保存成员去重并覆盖原成员")
    void shouldSaveMembersWithDedup() {
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(2L), user(3L)));

        ProjectMemberSaveRequest request = new ProjectMemberSaveRequest();
        ProjectMemberSaveRequest.Item owner = new ProjectMemberSaveRequest.Item();
        owner.setUserId(2L);
        owner.setMemberRole("owner");
        ProjectMemberSaveRequest.Item handler = new ProjectMemberSaveRequest.Item();
        handler.setUserId(3L);
        ProjectMemberSaveRequest.Item duplicate = new ProjectMemberSaveRequest.Item();
        duplicate.setUserId(2L);
        duplicate.setMemberRole("HANDLER");
        request.setMembers(List.of(owner, handler, duplicate));

        service.save(1L, request);

        verify(memberMapper).delete(any());
        ArgumentCaptor<BizProjectMember> captor = ArgumentCaptor.forClass(BizProjectMember.class);
        verify(memberMapper, times(2)).insert(captor.capture());
        assertThat(captor.getAllValues()).extracting(BizProjectMember::getUserId).containsExactly(2L, 3L);
        assertThat(captor.getAllValues().get(0).getMemberRole()).isEqualTo(BizProjectMember.ROLE_OWNER);
        assertThat(captor.getAllValues().get(1).getMemberRole()).isEqualTo(BizProjectMember.ROLE_HANDLER);
    }

    @Test
    @DisplayName("项目不存在时拒绝保存")
    void shouldRejectMissingProject() {
        ProjectMemberSaveRequest request = new ProjectMemberSaveRequest();
        request.setMembers(List.of());

        assertThatThrownBy(() -> service.save(2L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("项目不存在");
        verify(memberMapper, never()).delete(any());
    }

    @Test
    @DisplayName("成员角色非法时拒绝保存")
    void shouldRejectInvalidRole() {
        ProjectMemberSaveRequest request = new ProjectMemberSaveRequest();
        ProjectMemberSaveRequest.Item item = new ProjectMemberSaveRequest.Item();
        item.setUserId(2L);
        item.setMemberRole("VIEWER");
        request.setMembers(List.of(item));

        assertThatThrownBy(() -> service.save(1L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("OWNER 或 HANDLER");
    }

    @Test
    @DisplayName("存在无效成员账号时拒绝保存")
    void shouldRejectUnknownUser() {
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(2L)));
        ProjectMemberSaveRequest request = new ProjectMemberSaveRequest();
        ProjectMemberSaveRequest.Item item = new ProjectMemberSaveRequest.Item();
        item.setUserId(2L);
        ProjectMemberSaveRequest.Item missing = new ProjectMemberSaveRequest.Item();
        missing.setUserId(99L);
        request.setMembers(List.of(item, missing));

        assertThatThrownBy(() -> service.save(1L, request))
                .isInstanceOf(BizException.class)
                .hasMessageContaining("无效的成员账号");
    }

    @Test
    @DisplayName("成员列表回填账号与姓名")
    void shouldListMembersWithUserInfo() {
        BizProjectMember row = new BizProjectMember();
        row.setProjectId(1L);
        row.setUserId(2L);
        row.setMemberRole(BizProjectMember.ROLE_OWNER);
        when(memberMapper.selectList(any())).thenReturn(List.of(row));
        when(userMapper.selectBatchIds(any())).thenReturn(List.of(user(2L)));

        List<ProjectMemberVO> members = service.list(1L);

        assertThat(members).hasSize(1);
        assertThat(members.get(0).getUsername()).isEqualTo("user2");
        assertThat(members.get(0).getRealName()).isEqualTo("用户2");
    }

    private SysUser user(Long id) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setUsername("user" + id);
        user.setRealName("用户" + id);
        return user;
    }
}
