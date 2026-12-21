package cn.com.css.biz.dto;

import cn.com.css.biz.entity.BizSyncCursor;
import cn.com.css.biz.entity.BizSyncLog;
import lombok.Data;

import java.util.List;

@Data
public class SyncOverviewVO {

    private List<BizSyncCursor> cursors;
    private long pendingProjects;
    private long pendingResults;
    /** 回传失败且尚未成功回传的项目数，用于页面「重推失败」入口。 */
    private long retryableResults;
    private BizSyncLog lastInbound;
    private BizSyncLog lastOutbound;
}
