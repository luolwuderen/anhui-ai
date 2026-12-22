package cn.com.css.biz.service;

import cn.com.css.biz.dto.ReviewerRegionSaveRequest;
import cn.com.css.biz.dto.ReviewerRegionVO;

import java.util.List;

public interface ReviewerRegionService {

    List<ReviewerRegionVO> listByUser(Long userId);

    void save(Long userId, ReviewerRegionSaveRequest request);
}
