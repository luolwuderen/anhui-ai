package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

@Data
public class ReviewDetailVO {

    private ReviewProjectVO project;
    private List<ReviewItemVO> items;
    private List<ReviewConclusionElemVO> conclusionElems;
    private List<ReviewTrailVO> trail;
}
