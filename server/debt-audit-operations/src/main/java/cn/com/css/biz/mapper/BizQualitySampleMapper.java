package cn.com.css.biz.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import cn.com.css.biz.dto.QualitySampleStatsVO;
import cn.com.css.biz.dto.QualitySampleVO;
import cn.com.css.biz.entity.BizQualitySample;
import cn.com.css.common.annotation.DataScope;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface BizQualitySampleMapper extends BaseMapper<BizQualitySample> {

    @DataScope(table = "biz_task")
    IPage<QualitySampleVO> selectSamplePage(IPage<QualitySampleVO> page,
                                            @Param("batchId") Long batchId,
                                            @Param("result") String result,
                                            @Param("keyword") String keyword);

    @DataScope(table = "biz_task")
    QualitySampleStatsVO selectSampleStats(@Param("batchId") Long batchId);

    List<QualitySampleVO> selectRecent(@Param("batchId") Long batchId, @Param("limit") int limit);

    int countByNoPrefix(@Param("prefix") String prefix);
}
