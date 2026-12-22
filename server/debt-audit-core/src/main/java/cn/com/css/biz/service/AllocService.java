package cn.com.css.biz.service;

import cn.com.css.biz.dto.AllocPageResult;
import cn.com.css.biz.dto.AssignRequest;
import cn.com.css.biz.dto.FlowLogVO;
import cn.com.css.biz.dto.ReviewerCandidateVO;
import cn.com.css.common.api.PageQuery;

import java.util.List;

public interface AllocService {

    AllocPageResult page(PageQuery query, String tab, String projectName, String projectCode,
                         String keyword, String region, String regionCode, String status,
                         Long taskId, String tier);

    List<ReviewerCandidateVO> reviewers(Long taskId, Long projectId, String regionCode, String tier);

    int assign(AssignRequest request, boolean reassign, String assignType);

    List<FlowLogVO> flowLogs(Long taskId, Long projectId);
}
