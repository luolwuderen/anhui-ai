package cn.com.css.biz.service;

import cn.com.css.biz.dto.ProjectMemberSaveRequest;
import cn.com.css.biz.dto.ProjectMemberVO;

import java.util.List;

/**
 * 项目成员维护：成员关系决定业务人员可见的项目知识库。
 */
public interface ProjectMemberService {

    List<ProjectMemberVO> list(Long projectId);

    List<ProjectMemberVO> save(Long projectId, ProjectMemberSaveRequest request);

    /** 可选成员：仅启用账号，按用户名或姓名模糊匹配，最多 50 条 */
    List<ProjectMemberVO> candidates(String keyword);
}
