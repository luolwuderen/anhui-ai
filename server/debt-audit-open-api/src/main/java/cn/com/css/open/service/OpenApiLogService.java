package cn.com.css.open.service;

/**
 * 开放接口调用日志（T11-13）：记录调用方、路径、状态与耗时；超期日志按参数保留天数清理。
 *
 * <p>日志写入失败不影响业务响应；清理采用节流触发（最快每小时一次），避免额外引入定时任务框架。
 */
public interface OpenApiLogService {

    void record(String appKey, Long tenantId, String method, String path, int status,
        long durationMs, String ip);

    /** 清理超过保留天数的调用日志，节流执行。 */
    void cleanExpired();
}
