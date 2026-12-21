package cn.com.css.biz.service;

import cn.com.css.biz.dto.PilotBatchVO;
import cn.com.css.biz.dto.PilotDetailVO;
import cn.com.css.biz.dto.PilotStatsVO;
import cn.com.css.biz.dto.PilotTaskOptionVO;
import cn.com.css.biz.dto.SavePilotBatchRequest;
import cn.com.css.biz.entity.BizPilotBatch;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

import java.util.List;

public interface PilotService {

    PageResult<PilotBatchVO> page(PageQuery query, String keyword, String status);

    PilotStatsVO stats();

    List<PilotTaskOptionVO> taskOptions();

    Long create(SavePilotBatchRequest request);

    PilotBatchVO start(Long id);

    PilotDetailVO detail(Long id);

    String reportFileName(Long id);

    byte[] report(Long id);

    String configFileName(Long id);

    byte[] configAssets(Long id);

    BizPilotBatch require(Long id);
}
