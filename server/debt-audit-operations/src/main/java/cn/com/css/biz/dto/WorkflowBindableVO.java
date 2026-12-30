package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 任务配置可选执行流程：「已接入本地台账的流程」与「工作流应用侧尚未接入的应用」。
 * 两段数据同源于工作流应用清单，保证任务下拉与「工作流应用」页面一致。
 */
@Data
public class WorkflowBindableVO {

    private List<WorkflowVO> workflows;
    /** 尚未接入本地流程台账的 Dify 应用，选中后由后端按需接入 */
    private List<WorkflowDifyAppVO> unboundApps;
}
