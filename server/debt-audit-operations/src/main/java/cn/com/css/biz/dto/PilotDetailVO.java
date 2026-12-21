package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

@Data
public class PilotDetailVO {

    private PilotBatchVO batch;
    private List<PilotProjectVO> projects;
    private List<QualitySampleVO> samples;
    private QualitySampleStatsVO sampleStats;
}
