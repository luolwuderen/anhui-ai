package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

@Data
public class ReviewerRegionSaveRequest {

    /** 全量覆盖该用户的审核区划授权；空列表表示清空。 */
    private List<Item> regions;

    @Data
    public static class Item {
        private String regionCode;
        private String reviewerTier;
    }
}
