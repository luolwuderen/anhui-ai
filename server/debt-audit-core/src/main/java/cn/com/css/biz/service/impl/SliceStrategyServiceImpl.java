package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.SliceStrategy;
import cn.com.css.biz.dto.SliceStrategyVO;
import cn.com.css.biz.service.SliceStrategyService;
import cn.com.css.system.entity.SysParam;
import cn.com.css.system.mapper.SysParamMapper;

import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * {@link SliceStrategyService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class SliceStrategyServiceImpl implements SliceStrategyService {

    private static final Logger log = LoggerFactory.getLogger(SliceStrategyService.class);




    private static final List<String> KEYS = List.of(
            KEY_CHUNK_SIZE, KEY_OVERLAP, KEY_SECTION_MAX, KEY_TABLE_MAX, KEY_HEADING_DETECT);

    private final SysParamMapper paramMapper;

    @Override
    public SliceStrategy current() {
        return normalize(null, null, null, null, null);
    }

    @Override
    public SliceStrategy normalize(Integer chunkSize, Integer overlap, Integer sectionMax,
                                   Integer tableMax, Boolean headingDetect) {
        Map<String, String> values = readAll();
        int baseChunkSize = clamp(intValue(values.get(KEY_CHUNK_SIZE), DEFAULT_CHUNK_SIZE),
                CHUNK_SIZE_MIN, CHUNK_SIZE_MAX);
        int baseOverlap = Math.max(0, intValue(values.get(KEY_OVERLAP), DEFAULT_OVERLAP));
        int baseSectionMax = clamp(intValue(values.get(KEY_SECTION_MAX), DEFAULT_SECTION_MAX),
                SECTION_MAX_MIN, SECTION_MAX_MAX);
        int baseTableMax = clamp(intValue(values.get(KEY_TABLE_MAX), DEFAULT_TABLE_MAX),
                TABLE_MAX_MIN, TABLE_MAX_MAX);
        boolean baseHeading = boolValue(values.get(KEY_HEADING_DETECT), DEFAULT_HEADING_DETECT);

        int size = chunkSize == null ? baseChunkSize : clamp(chunkSize, CHUNK_SIZE_MIN, CHUNK_SIZE_MAX);
        int ov = overlap == null ? baseOverlap : Math.max(0, overlap);
        int secMax = sectionMax == null ? baseSectionMax : clamp(sectionMax, SECTION_MAX_MIN, SECTION_MAX_MAX);
        int tblMax = tableMax == null ? baseTableMax : clamp(tableMax, TABLE_MAX_MIN, TABLE_MAX_MAX);
        boolean heading = headingDetect == null ? baseHeading : headingDetect;
        return new SliceStrategy(size, Math.min(ov, size / 2), secMax, tblMax, heading);
    }

    @Override
    public SliceStrategyVO describe() {
        SliceStrategy current = current();
        SliceStrategyVO vo = new SliceStrategyVO();
        vo.setChunkSize(current.chunkSize());
        vo.setOverlap(current.overlap());
        vo.setSectionMax(current.sectionMax());
        vo.setTableMax(current.tableMax());
        vo.setHeadingDetect(current.headingDetect());

        vo.setDefaultChunkSize(DEFAULT_CHUNK_SIZE);
        vo.setDefaultOverlap(DEFAULT_OVERLAP);
        vo.setDefaultSectionMax(DEFAULT_SECTION_MAX);
        vo.setDefaultTableMax(DEFAULT_TABLE_MAX);
        vo.setDefaultHeadingDetect(DEFAULT_HEADING_DETECT);

        vo.setChunkSizeMin(CHUNK_SIZE_MIN);
        vo.setChunkSizeMax(CHUNK_SIZE_MAX);
        vo.setOverlapMin(0);
        vo.setOverlapMax(current.chunkSize() / 2);
        vo.setSectionMaxMin(SECTION_MAX_MIN);
        vo.setSectionMaxMax(SECTION_MAX_MAX);
        vo.setTableMaxMin(TABLE_MAX_MIN);
        vo.setTableMaxMax(TABLE_MAX_MAX);
        vo.setParamKeys(KEYS);
        vo.setNotice("参数在「系统管理 / 参数配置」（分类 AI 模型）中修改，保存后下次入库即时生效；"
                + "试算区填写的参数仅用于预览，不落库。");
        return vo;
    }

    private Map<String, String> readAll() {
        Map<String, String> values = new HashMap<>();
        List<SysParam> params = paramMapper.selectParams(KEYS);
        if (params != null) {
            for (SysParam param : params) {
                if (param.getParamKey() != null && param.getParamValue() != null) {
                    values.put(param.getParamKey(), param.getParamValue().trim());
                }
            }
        }
        return values;
    }

    private int intValue(String raw, int fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(raw);
        } catch (NumberFormatException e) {
            log.warn("切片参数值非法，回落默认值：raw={}，默认={}", raw, fallback);
            return fallback;
        }
    }

    private boolean boolValue(String raw, boolean fallback) {
        if (raw == null || raw.isBlank()) {
            return fallback;
        }
        if ("true".equalsIgnoreCase(raw)) {
            return true;
        }
        if ("false".equalsIgnoreCase(raw)) {
            return false;
        }
        log.warn("切片开关参数值非法，回落默认值：raw={}，默认={}", raw, fallback);
        return fallback;
    }

    private int clamp(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }
}
