package cn.com.css.biz.service;

import cn.com.css.biz.dto.SyncLogItemVO;
import cn.com.css.biz.dto.SyncOverviewVO;
import cn.com.css.biz.entity.BizSyncLog;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

import java.util.List;

/**
 * 数据对接：向一体化债务系统增量抽取待评审项目、回传评审结果。
 * 抽取按水位分页拉取，以项目编码幂等写入候选池；回传以轮次项目ID幂等，
 * 成功写回执，失败只留失败明细（不写 biz_sync_result），便于重推。
 * 外呼不在数据库事务内执行，避免网络异常回滚已记录的批次日志。
 */
public interface SyncService {

    PageResult<SyncLogItemVO> page(PageQuery query, String keyword, String batch,
        String direction, String status);

    /** 同步明细中出现过的申报批次，用于页面批次筛选。 */
    List<String> batches();

    SyncOverviewVO overview();

    /** 定时抽取开关：读取参数 sync.pull.enabled，异常或未配置按关闭处理。 */
    boolean autoPullEnabled();

    BizSyncLog pull(Long userId);

    /**
     * 增量抽取待评审项目：读取水位分页拉取，按项目编码幂等写候选池；
     * 水位只推进到已成功处理的最大上游更新时间，失败批次保留原水位。
     */
    BizSyncLog pull(Long userId, String triggerType);

    BizSyncLog push(Long userId);

    /** 回传评审结果：已完成人工复核且未成功回传的轮次项目。 */
    BizSyncLog push(Long userId, String triggerType);

    /** 仅重推失败明细：取失败且未成功回传的轮次项目，重试成功后不再出现。 */
    BizSyncLog retryPush(Long userId);
}
