package cn.com.css.biz.task;

import cn.com.css.biz.event.ProjectDataReadyEvent;
import cn.com.css.biz.service.TaskAutoTriggerService;
import lombok.RequiredArgsConstructor;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * 批次数据就绪事件的监听入口：同步在抽取线程内执行，直接复用发布方的租户上下文，
 * 只做派发记录与立即触发，不阻塞抽取主流程（异常在服务内部消化并记录日志）。
 */
@Component
@RequiredArgsConstructor
public class TaskAutoTriggerListener {

    private final TaskAutoTriggerService taskAutoTriggerService;

    @EventListener
    public void onDataReady(ProjectDataReadyEvent event) {
        taskAutoTriggerService.onDataReady(event);
    }
}
