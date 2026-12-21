package cn.com.css.biz.service;

import cn.com.css.biz.entity.BizTaskTrigger;
import cn.com.css.biz.event.ProjectDataReadyEvent;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 任务自动触发（AUTO）：把「批次数据就绪 / 新项目入库」事件按任务配置落到派发记录，
 * 立即触发的事件当场派发，延迟事件由调度到点派发；失败按任务重试策略重新排队。
 *
 * <p>去重：同一任务 + 同一事件 + 同一事件键只入队一次（库表唯一键），避免重复抽取批次重复触发；
 * 领取：派发前用条件更新把记录从待派发改为派发中，多实例下只有一个线程能领到。
 */
public interface TaskAutoTriggerService {

    /** 事件到达：为匹配的自动执行任务建立派发记录，立即触发类型的当场派发。 */
    void onDataReady(ProjectDataReadyEvent event);

    /** 到点派发：返回是否真正发起了一次执行。 */
    boolean fire(Long triggerId);

    /** 待派发且已到点的记录，按计划时间升序。 */
    List<BizTaskTrigger> dueTriggers(LocalDateTime now, int limit);

    /** 实例异常退出会留下派发中记录，超时后重新排队，避免事件永久卡住。 */
    int requeueStaleFiring(LocalDateTime before);

    /** 事件消费开关：读取参数 task.event.enabled，缺省视为开启。 */
    boolean enabled();
}
