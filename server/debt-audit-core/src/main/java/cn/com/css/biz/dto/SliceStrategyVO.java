package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 切片策略展示（T11-04）：当前生效值、内置默认值、可取范围与参数键，
 * 供知识库页展示并在系统参数页修改，不在前端写死口径。
 */
@Data
public class SliceStrategyVO {

    private Integer chunkSize;
    private Integer overlap;
    private Integer sectionMax;
    private Integer tableMax;
    private Boolean headingDetect;

    private Integer defaultChunkSize;
    private Integer defaultOverlap;
    private Integer defaultSectionMax;
    private Integer defaultTableMax;
    private Boolean defaultHeadingDetect;

    private Integer chunkSizeMin;
    private Integer chunkSizeMax;
    private Integer overlapMin;
    private Integer overlapMax;
    private Integer sectionMaxMin;
    private Integer sectionMaxMax;
    private Integer tableMaxMin;
    private Integer tableMaxMax;

    /** 参数键：在系统参数页按此键检索修改，保存后即时生效 */
    private List<String> paramKeys;
    private String notice;
}
