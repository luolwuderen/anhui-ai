package cn.com.css.biz.workflow;

import java.util.List;
import java.util.Map;

/**
 * 项目结论口径：编排节点输出与任务执行回写共用一套映射，避免两处各写一套判定。
 *
 * <p>映射规则固定且可解释：风险等级 LOW 视为通过、HIGH 视为不通过、MEDIUM / UNKNOWN 视为依据不足；
 * 节点显式给出的 PASS / FAIL / INSUFFICIENT 结论优先于风险等级，未知取值一律返回 null（不猜结论）。
 */
public final class ProjectConclusion {

    public static final String PASS = "PASS";
    public static final String FAIL = "FAIL";
    public static final String INSUFFICIENT = "INSUFFICIENT";

    private ProjectConclusion() {
    }

    /** 结论值归一：仅接受 PASS / FAIL / INSUFFICIENT，其它取值返回 null。 */
    public static String normalize(Object value) {
        if (value == null) {
            return null;
        }
        String text = value.toString().trim().toUpperCase();
        return switch (text) {
            case PASS, FAIL, INSUFFICIENT -> text;
            default -> null;
        };
    }

    /** 风险等级归一为系统支持的 LOW/MEDIUM/HIGH，未知值返回 null。 */
    public static String normalizeRisk(Object risk) {
        if (risk == null) {
            return null;
        }
        return switch (risk.toString().trim().toUpperCase()) {
            case "LOW", "MEDIUM", "HIGH" -> risk.toString().trim().toUpperCase();
            default -> null;
        };
    }

    /** 风险等级映射为执行明细结论。 */
    public static String ofRisk(Object risk) {
        String normalized = normalizeRisk(risk);
        if (normalized == null && risk != null
                && "UNKNOWN".equalsIgnoreCase(risk.toString().trim())) {
            return INSUFFICIENT;
        }
        if (normalized == null) {
            return null;
        }
        return switch (normalized) {
            case "LOW" -> PASS;
            case "HIGH" -> FAIL;
            case "MEDIUM" -> INSUFFICIENT;
            default -> null;
        };
    }

    /**
     * 从流程输出取项目结论：优先 {@code projects} 数组首条的 status，
     * 其次 {@code riskLevel}，最后 {@code conclusion}（可能是结论值也可能是风险等级）。
     */
    public static String fromOutput(Map<String, Object> output) {
        if (output == null || output.isEmpty()) {
            return null;
        }
        Object projects = output.get("projects");
        if (projects instanceof List<?> list) {
            for (Object item : list) {
                if (item instanceof Map<?, ?> map) {
                    String status = normalize(map.get("status"));
                    if (status != null) {
                        return status;
                    }
                    String byRisk = ofRisk(map.get("riskLevel"));
                    if (byRisk != null) {
                        return byRisk;
                    }
                }
            }
        }
        String byRisk = ofRisk(output.get("riskLevel"));
        if (byRisk != null) {
            return byRisk;
        }
        Object conclusion = output.get("conclusion");
        if (conclusion instanceof Map<?, ?> map) {
            String status = normalize(map.get("status"));
            if (status != null) {
                return status;
            }
            return ofRisk(map.get("riskLevel"));
        }
        String normalized = normalize(conclusion);
        return normalized != null ? normalized : ofRisk(conclusion);
    }
}
