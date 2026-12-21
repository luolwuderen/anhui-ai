package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class SensitiveScanVO {

    private int total;
    private int redHits;
    private int amberHits;
    /** 命中红线且动作为 BLOCK 时为 true，应拦截后续规则引擎执行 */
    private boolean blocked;
    /** DICTIONARY 词库 / DICTIONARY+MODEL 词库加语义命中 */
    private String method;
    private String notice;
    private List<Hit> hits = new ArrayList<>();

    @Data
    public static class Hit {
        private String word;
        private String category;
        private String level;
        private String action;
        private String snippet;
    }
}
