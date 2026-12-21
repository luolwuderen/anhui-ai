package cn.com.css.system.service;

import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.system.dto.ReleaseOverviewVO;
import cn.com.css.system.dto.ReleasePublishRequest;
import cn.com.css.system.entity.SysBackupRecord;
import cn.com.css.system.entity.SysReleaseRecord;

import java.util.List;

/**
 * 版本发布与备份（系统管理）：发布申请、回滚申请、手动备份与恢复申请统一留痕。
 * 本服务只登记与校验申请，真实升级/备份/恢复由运维在停机窗口执行后回填结果。
 */
public interface ReleaseService {

    public static final String STATUS_PENDING = "PENDING";

    public static final String STATUS_SUCCESS = "SUCCESS";

    public static final String STATUS_FAILED = "FAILED";

    public static final String STATUS_RUNNING = "RUNNING";

    /**
     * 概览卡片：当前生效版本取最近一条成功发布记录，统计按全量记录聚合。
     */
    ReleaseOverviewVO overview();

    PageResult<SysReleaseRecord> pageReleases(PageQuery query, String keyword, String status);

    List<SysBackupRecord> backups();

    /**
     * 发起发布：版本号唯一，提交后进入待复核，不直接标记成功。
     */
    void publish(ReleasePublishRequest request);

    /**
     * 回滚申请：仅允许回滚到已成功发布的版本，登记为待复核记录。
     */
    void rollback(String version);

    /**
     * 立即备份：登记一次全量备份作业（进行中），实际执行与结果由运维回填。
     */
    void backupNow();

    /**
     * 恢复申请：仅允许使用成功的备份，登记为待复核的恢复作业。
     */
    void restore(Long backupId);
}
