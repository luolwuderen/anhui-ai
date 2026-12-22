package cn.com.css.biz.service.impl;

import cn.com.css.biz.dto.RegionTreeVO;
import cn.com.css.biz.entity.BizRegion;
import cn.com.css.biz.mapper.BizRegionMapper;
import cn.com.css.biz.service.RegionService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class RegionServiceImpl implements RegionService {

    private static final Pattern REGION_CODE_PATTERN = Pattern.compile("\\d{6}");

    private final BizRegionMapper regionMapper;

    @Override
    @Transactional(readOnly = true)
    public List<RegionTreeVO> tree() {
        List<BizRegion> regions = listEnabled();
        Map<String, RegionTreeVO> nodes = new LinkedHashMap<>();
        for (BizRegion region : regions) {
            nodes.put(region.getCode(), toNode(region));
        }
        List<RegionTreeVO> roots = new ArrayList<>();
        for (BizRegion region : regions) {
            RegionTreeVO node = nodes.get(region.getCode());
            RegionTreeVO parent = nodes.get(region.getParentCode());
            if (parent != null) {
                parent.getChildren().add(node);
            } else {
                roots.add(node);
            }
        }
        return roots;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> scopeCodes(String code) {
        if (!StringUtils.hasText(code)) {
            return List.of();
        }
        List<BizRegion> regions = listEnabled();
        Map<String, List<BizRegion>> childrenByParent = new LinkedHashMap<>();
        for (BizRegion region : regions) {
            childrenByParent.computeIfAbsent(region.getParentCode(), key -> new ArrayList<>()).add(region);
        }

        List<String> result = new ArrayList<>();
        List<String> pending = new ArrayList<>();
        result.add(code.trim());
        pending.add(code.trim());
        while (!pending.isEmpty()) {
            String parentCode = pending.remove(pending.size() - 1);
            List<BizRegion> children = childrenByParent.get(parentCode);
            if (children == null) {
                continue;
            }
            for (BizRegion child : children) {
                result.add(child.getCode());
                pending.add(child.getCode());
            }
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> ancestorCodes(String code) {
        if (!StringUtils.hasText(code)) {
            return List.of();
        }
        List<BizRegion> regions = listEnabled();
        Map<String, BizRegion> byCode = new LinkedHashMap<>();
        for (BizRegion region : regions) {
            byCode.put(region.getCode(), region);
        }
        List<String> result = new ArrayList<>();
        BizRegion current = byCode.get(code.trim());
        while (current != null) {
            result.add(current.getCode());
            if (!StringUtils.hasText(current.getParentCode())) {
                break;
            }
            current = byCode.get(current.getParentCode());
        }
        return result;
    }

    @Override
    @Transactional(readOnly = true)
    public List<String> scopeNames(String code) {
        if (!StringUtils.hasText(code)) {
            return List.of();
        }
        List<BizRegion> regions = listEnabled();
        List<String> codes = scopeCodes(code);
        List<String> names = new ArrayList<>();
        for (BizRegion region : regions) {
            if (codes.contains(region.getCode())) {
                names.add(region.getName());
            }
        }
        return names.stream().distinct().toList();
    }

    @Override
    @Transactional(readOnly = true)
    public String nameOf(String code) {
        if (!StringUtils.hasText(code)) {
            return null;
        }
        return listEnabled().stream()
                .filter(region -> region.getCode().equals(code.trim()))
                .map(BizRegion::getName)
                .findFirst()
                .orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public String resolveCode(String regionText, String projectCode) {
        List<BizRegion> regions = listEnabled();
        Map<String, BizRegion> byCode = new LinkedHashMap<>();
        for (BizRegion region : regions) {
            byCode.put(region.getCode(), region);
        }

        String text = trimToNull(regionText);
        if (text != null) {
            if (byCode.containsKey(text)) {
                return text;
            }
            if ("省本级".equals(text) && byCode.containsKey("340000")) {
                return "340000";
            }
            if ("市本级".equals(text)) {
                return inferCityCode(projectCode, byCode);
            }

            Matcher codeMatcher = REGION_CODE_PATTERN.matcher(text);
            if (codeMatcher.find() && byCode.containsKey(codeMatcher.group())) {
                return codeMatcher.group();
            }

            BizRegion exact = regions.stream()
                    .filter(region -> region.getName().equals(text))
                    .max(Comparator.comparingInt((BizRegion region) -> levelOrZero(region.getLevel()))
                            .thenComparing(region -> region.getName().length()))
                    .orElse(null);
            if (exact != null) {
                return exact.getCode();
            }

            BizRegion contained = regions.stream()
                    .filter(region -> text.contains(region.getName()))
                    .max(Comparator.comparingInt((BizRegion region) -> levelOrZero(region.getLevel()))
                            .thenComparing(region -> region.getName().length()))
                    .orElse(null);
            if (contained != null) {
                return contained.getCode();
            }
        }

        return inferRegionCode(projectCode, byCode);
    }

    private List<BizRegion> listEnabled() {
        return regionMapper.selectList(new LambdaQueryWrapper<BizRegion>()
                .eq(BizRegion::getStatus, 1)
                .orderByAsc(BizRegion::getSortNo)
                .orderByAsc(BizRegion::getCode));
    }

    private RegionTreeVO toNode(BizRegion region) {
        RegionTreeVO node = new RegionTreeVO();
        node.setCode(region.getCode());
        node.setName(region.getName());
        node.setParentCode(region.getParentCode());
        node.setLevel(region.getLevel());
        return node;
    }

    private Integer levelOrZero(Integer level) {
        return level == null ? 0 : level;
    }

    private String inferRegionCode(String projectCode, Map<String, BizRegion> byCode) {
        String prefix = sixDigitPrefix(projectCode);
        if (prefix != null && byCode.containsKey(prefix)) {
            return prefix;
        }
        return inferCityCode(projectCode, byCode);
    }

    private String inferCityCode(String projectCode, Map<String, BizRegion> byCode) {
        String prefix = sixDigitPrefix(projectCode);
        if (prefix == null) {
            return null;
        }
        String cityCode = prefix.substring(0, 4) + "00";
        return byCode.containsKey(cityCode) ? cityCode : null;
    }

    private String sixDigitPrefix(String projectCode) {
        String code = trimToNull(projectCode);
        if (code == null || code.length() < 6 || !code.substring(0, 6).chars().allMatch(Character::isDigit)) {
            return null;
        }
        return code.substring(0, 6);
    }

    private String trimToNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        return value.trim();
    }
}
