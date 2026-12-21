package cn.com.css.biz.ai;

/**
 * 置信度阈值分场景配置（T10-05 收尾）：
 * <p>
 * 阈值落 sys_param（category=AI，见 V52 迁移），运行时按场景读取；
 * 参数缺失或非法时回落 yml 默认值（SmallModelProperties / AiSimilarityProperties），
 * 最终统一夹取到 [0,1]。在系统参数页修改后即时生效，无需重启应用。
 */
public interface AiConfidenceService {

    public static final String SCENE_DOC_CLASSIFY = "doc_classify";

    public static final String SCENE_SENSITIVE = "sensitive";

    public static final String SCENE_MULTIMODAL = "multimodal";

    public static final String SCENE_SIMILARITY = "similarity";

    /**
     * 取指定场景的置信度阈值，已夹取到 [0,1]。
     * 未知场景回落 yml 默认值（同样夹取）。
     */
    double threshold(String scene);
}
