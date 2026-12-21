package cn.com.css.biz.service;

import cn.com.css.biz.dto.SliceStrategy;
import cn.com.css.biz.dto.SliceStrategyVO;

/**
 * 切片策略参数（T11-04）：片段长度、重叠字符、章节标题长度、表格片段上限与标题识别开关。
 * <p>
 * 参数落 sys_param（category=AI，见 V58 迁移），运行时读取，缺失或非法回落内置默认并告警，
 * 越界按边界夹取（重叠不超过片段长度一半）；在系统参数页修改后即时生效，无需重启。
 */
public interface SliceStrategyService {

    public static final String KEY_CHUNK_SIZE = "ai.slice.chunk_size";

    public static final String KEY_OVERLAP = "ai.slice.overlap";

    public static final String KEY_SECTION_MAX = "ai.slice.section_max";

    public static final String KEY_TABLE_MAX = "ai.slice.table_max";

    public static final String KEY_HEADING_DETECT = "ai.slice.heading_detect";

    public static final int DEFAULT_CHUNK_SIZE = 500;

    public static final int DEFAULT_OVERLAP = 80;

    public static final int DEFAULT_SECTION_MAX = 40;

    public static final int DEFAULT_TABLE_MAX = 1200;

    public static final boolean DEFAULT_HEADING_DETECT = true;

    public static final int CHUNK_SIZE_MIN = 200;

    public static final int CHUNK_SIZE_MAX = 2000;

    public static final int SECTION_MAX_MIN = 8;

    public static final int SECTION_MAX_MAX = 120;

    public static final int TABLE_MAX_MIN = 200;

    public static final int TABLE_MAX_MAX = 4000;

    /** 当前生效策略：按 sys_param 读取并归一化。 */
    SliceStrategy current();

    /**
     * 归一化策略：以当前生效值为基准，非空字段覆盖后夹取到合法区间。
     * 供试算预览按临时参数比较，不写库。
     */
    SliceStrategy normalize(Integer chunkSize, Integer overlap, Integer sectionMax,
        Integer tableMax, Boolean headingDetect);

    /** 展示当前策略与默认值、取值范围、参数键。 */
    SliceStrategyVO describe();
}
