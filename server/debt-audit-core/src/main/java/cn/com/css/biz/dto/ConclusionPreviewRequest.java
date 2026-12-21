package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class ConclusionPreviewRequest {

    private int passCnt;
    private int failCnt;
    private int naCnt;
    private int keyFailCnt;
}
