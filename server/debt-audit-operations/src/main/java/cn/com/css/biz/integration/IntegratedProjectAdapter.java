package cn.com.css.biz.integration;

import cn.com.css.biz.entity.BizProjectCandidate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * 上游待评审项目 → 候选池实体。
 * 字段映射集中在本类：必填缺失或类型不符时返回带原因的无效行，不写脏数据。
 */
@Component
public class IntegratedProjectAdapter {

    /** 候选池来源字典值：DEBT 表示由一体化债务系统同步。 */
    public static final String SOURCE_DEBT = "DEBT";

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /**
     * @param candidate     映射后的候选池实体，无效时为 null
     * @param updatedAt     上游更新时间，用于推进增量水位；缺失或无法解析时为 null
     * @param invalidReason 无效原因，有效时为 null
     */
    public record CandidateMapping(BizProjectCandidate candidate, LocalDateTime updatedAt, String invalidReason) {

        public boolean valid() {
            return invalidReason == null;
        }

        static CandidateMapping invalid(String reason) {
            return new CandidateMapping(null, null, reason);
        }
    }

    public CandidateMapping map(Map<String, Object> raw) {
        if (raw == null || raw.isEmpty()) {
            return CandidateMapping.invalid("上游返回空项目数据");
        }
        String code = text(raw, "projectCode", "project_code", "code");
        String name = text(raw, "projectName", "project_name", "name");

        BizProjectCandidate candidate = new BizProjectCandidate();
        candidate.setProjectCode(code);
        candidate.setProjectName(trim(name, 200));
        candidate.setRegion(trim(text(raw, "region", "areaCode", "area_code"), 50));
        candidate.setBatch(trim(text(raw, "batch", "declareBatch", "declare_batch"), 80));
        candidate.setUnit(trim(text(raw, "unit", "declareUnit", "declare_unit"), 100));
        candidate.setProjectType(trim(text(raw, "projectType", "project_type"), 50));
        candidate.setFundField(trim(text(raw, "fundField", "fund_field"), 80));
        candidate.setSource(SOURCE_DEBT);
        candidate.setImported(0);
        candidate.setCreateTime(LocalDateTime.now());

        LocalDateTime updatedAt = time(raw, "updatedAt", "updated_at", "updateTime", "update_time");
        if (code == null) {
            return new CandidateMapping(candidate, updatedAt, "缺少项目编码 projectCode");
        }
        if (code.length() > 50) {
            return new CandidateMapping(candidate, updatedAt, "项目编码超过 50 个字符：" + code);
        }
        if (name == null) {
            return new CandidateMapping(candidate, updatedAt, "项目 " + code + " 缺少项目名称 projectName");
        }
        BigDecimal applyAmount;
        try {
            applyAmount = amount(raw, "applyAmount", "apply_amount");
        } catch (NumberFormatException e) {
            return new CandidateMapping(candidate, updatedAt, "项目 " + code + " 的申请金额不是合法数值");
        }
        candidate.setApplyAmount(applyAmount == null ? BigDecimal.ZERO : applyAmount);
        return new CandidateMapping(candidate, updatedAt, null);
    }

    private String text(Map<String, Object> raw, String... keys) {
        for (String key : keys) {
            Object value = raw.get(key);
            if (value != null && !value.toString().isBlank()) {
                return value.toString().trim();
            }
        }
        return null;
    }

    private String trim(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }

    private BigDecimal amount(Map<String, Object> raw, String... keys) {
        for (String key : keys) {
            Object value = raw.get(key);
            if (value == null || value.toString().isBlank()) {
                continue;
            }
            if (value instanceof Number number) {
                return new BigDecimal(number.toString());
            }
            return new BigDecimal(value.toString().trim().replace(",", ""));
        }
        return null;
    }

    private LocalDateTime time(Map<String, Object> raw, String... keys) {
        String value = text(raw, keys);
        if (value == null) {
            return null;
        }
        String normalized = value.replace('T', ' ');
        if (normalized.length() > 19) {
            normalized = normalized.substring(0, 19);
        }
        try {
            return LocalDateTime.parse(normalized, DATE_TIME);
        } catch (RuntimeException ignored) {
            // 无法解析到秒时退化为按日期取当天零点，仍不可用则视为未提供更新时间
        }
        try {
            return LocalDate.parse(normalized.substring(0, Math.min(10, normalized.length()))).atStartOfDay();
        } catch (RuntimeException ignored) {
            return null;
        }
    }
}
