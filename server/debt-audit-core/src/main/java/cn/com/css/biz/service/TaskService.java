package cn.com.css.biz.service;

import cn.com.css.biz.dto.SaveTaskRequest;
import cn.com.css.biz.dto.TaskDetailVO;
import cn.com.css.biz.dto.TaskVO;
import cn.com.css.biz.entity.BizTask;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;

public interface TaskService {

    PageResult<TaskVO> page(PageQuery query, String keyword, String publishStatus);

    TaskDetailVO detail(Long id);

    Long create(SaveTaskRequest request);

    void update(Long id, SaveTaskRequest request);

    void publish(Long id);

    void disable(Long id);

    void delete(Long id);

    BizTask requireAccessible(Long id);
}
