package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

@Data
public class ReviewBatchRequest {

    private List<Item> items;
    private String opinion;

    @Data
    public static class Item {
        private Long runProjectId;
        private String result;
        private String opinion;
    }
}
