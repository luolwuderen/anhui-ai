package cn.com.css.biz.service.impl;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.auth.LoginUser;
import cn.com.css.biz.dto.ReviewerRegionSaveRequest;
import cn.com.css.biz.dto.ReviewerRegionVO;
import cn.com.css.biz.entity.BizReviewerRegion;
import cn.com.css.biz.mapper.BizReviewerRegionMapper;
import cn.com.css.biz.service.RegionService;
import cn.com.css.biz.service.ReviewerRegionService;
import cn.com.css.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class ReviewerRegionServiceImpl implements ReviewerRegionService {

    private final BizReviewerRegionMapper reviewerRegionMapper;
    private final RegionService regionService;

    @Override
    @Transactional(readOnly = true)
    public List<ReviewerRegionVO> listByUser(Long userId) {
        List<BizReviewerRegion> rows = reviewerRegionMapper.selectList(
                new LambdaQueryWrapper<BizReviewerRegion>()
                        .eq(BizReviewerRegion::getUserId, userId)
                        .orderByAsc(BizReviewerRegion::getReviewerTier)
                        .orderByAsc(BizReviewerRegion::getRegionCode));
        List<ReviewerRegionVO> result = new ArrayList<>();
        for (BizReviewerRegion row : rows) {
            ReviewerRegionVO vo = new ReviewerRegionVO();
            vo.setRegionCode(row.getRegionCode());
            vo.setRegionName(regionService.nameOf(row.getRegionCode()));
            vo.setReviewerTier(row.getReviewerTier());
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional
    public void save(Long userId, ReviewerRegionSaveRequest request) {
        LoginUser current = CurrentUserHolder.get();
        Long tenantId = current == null ? null : current.getTenantId();
        if (tenantId == null || reviewerRegionMapper.countAssignableUser(userId, tenantId) == 0) {
            throw new BizException("审核人员账号不存在、已停用或为受保护账号");
        }

        List<ReviewerRegionSaveRequest.Item> items = request == null || request.getRegions() == null
                ? List.of() : request.getRegions();
        Set<String> uniqueKeys = new HashSet<>();
        List<BizReviewerRegion> toInsert = new ArrayList<>();
        for (ReviewerRegionSaveRequest.Item item : items) {
            if (item == null || !StringUtils.hasText(item.getRegionCode())
                    || !StringUtils.hasText(item.getReviewerTier())) {
                throw new BizException("审核区划和层级不能为空");
            }
            String code = item.getRegionCode().trim();
            String tier = item.getReviewerTier().trim().toUpperCase();
            if (!BizReviewerRegion.TIER_CITY.equals(tier) && !BizReviewerRegion.TIER_PROVINCE.equals(tier)) {
                throw new BizException("审核层级不合法");
            }
            if (regionService.nameOf(code) == null) {
                throw new BizException("区划编码不存在：" + code);
            }
            String key = tier + "@" + code;
            if (!uniqueKeys.add(key)) {
                continue;
            }
            BizReviewerRegion entity = new BizReviewerRegion();
            entity.setUserId(userId);
            entity.setRegionCode(code);
            entity.setReviewerTier(tier);
            toInsert.add(entity);
        }

        reviewerRegionMapper.delete(new LambdaQueryWrapper<BizReviewerRegion>()
                .eq(BizReviewerRegion::getUserId, userId));
        for (BizReviewerRegion entity : toInsert) {
            reviewerRegionMapper.insert(entity);
        }
    }
}
