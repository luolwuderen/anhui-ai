package cn.com.css.biz.mapper;

import cn.com.css.biz.dto.AllocProjectVO;
import cn.com.css.biz.dto.ReviewerCandidateVO;
import cn.com.css.biz.entity.BizProjectAssignment;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizProjectAssignmentMapper extends BaseMapper<BizProjectAssignment> {

    IPage<AllocProjectVO> selectAllocPage(IPage<AllocProjectVO> page,
                                          @Param("assigned") boolean assigned,
                                          @Param("projectName") String projectName,
                                          @Param("projectCode") String projectCode,
                                          @Param("keyword") String keyword,
                                          @Param("region") String region,
                                          @Param("regionCodes") List<String> regionCodes,
                                          @Param("regionNames") List<String> regionNames,
                                          @Param("status") String status,
                                          @Param("taskId") Long taskId,
                                          @Param("tierScope") String tierScope);

    List<ReviewerCandidateVO> selectCandidates(@Param("tenantId") Long tenantId,
                                                @Param("tier") String tier,
                                                @Param("regionCodes") List<String> regionCodes);
}
