package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.AiPromptDefaults;
import cn.com.css.biz.dto.AiPromptSaveRequest;
import cn.com.css.biz.dto.AiPromptVO;
import cn.com.css.biz.entity.BizAiPrompt;
import cn.com.css.biz.mapper.BizAiPromptMapper;
import cn.com.css.biz.service.AiPromptService;
import cn.com.css.common.exception.BizException;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.mapper.SysDictItemMapper;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * {@link AiPromptService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class AiPromptServiceImpl implements AiPromptService {

    private static final Logger log = LoggerFactory.getLogger(AiPromptService.class);

    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([A-Za-z0-9_]+)\\s*}}");
    private static final int MAX_VERSION = 9999;
    private static final String DICT_SCENE = "ai_scene";
    private static final String DICT_STATUS = "ai_prompt_status";
    private static final String DICT_VARIANT = "ai_prompt_variant";

    private final BizAiPromptMapper promptMapper;
    private final SysDictItemMapper dictItemMapper;

    @Override
    public List<AiPromptVO> prompts(String scene) {
        String filter = trim(scene);
        if (!filter.isEmpty() && !AiPromptDefaults.sceneSupported(filter)) {
            throw new BizException("提示词场景未纳管：" + filter);
        }
        List<BizAiPrompt> rows = promptMapper.selectList(new LambdaQueryWrapper<BizAiPrompt>()
                .eq(!filter.isEmpty(), BizAiPrompt::getScene, filter)
                .orderByAsc(BizAiPrompt::getScene)
                .orderByAsc(BizAiPrompt::getVariant)
                .orderByDesc(BizAiPrompt::getVersion));
        DictNames names = dictNames();
        return rows.stream().map(row -> toVO(row, names)).toList();
    }

    @Override
    public AiPromptVO detail(Long id) {
        return toVO(get(id), dictNames());
    }

    @Transactional
    @Override
    public AiPromptVO create(AiPromptSaveRequest request, String operator) {
        String scene = trim(request.getScene());
        String variant = trim(request.getVariant());
        if (variant.isEmpty()) {
            variant = BizAiPrompt.VARIANT_DEFAULT;
        }
        if (!AiPromptDefaults.sceneSupported(scene)) {
            throw new BizException("提示词场景未纳管：" + scene);
        }
        if (!AiPromptDefaults.variants(scene).contains(variant)) {
            throw new BizException("该场景不支持的提示词变体：" + variant);
        }
        validateTemplate(scene, variant, request.getUserTemplate());
        LocalDateTime now = LocalDateTime.now();
        BizAiPrompt entity = new BizAiPrompt();
        entity.setScene(scene);
        entity.setVariant(variant);
        entity.setVersion(nextVersion(scene, variant));
        entity.setSystemPrompt(request.getSystemPrompt());
        entity.setUserTemplate(request.getUserTemplate());
        entity.setVariables(String.join(",", AiPromptDefaults.variables(scene, variant)));
        entity.setStatus(BizAiPrompt.STATUS_DRAFT);
        entity.setBuiltin(0);
        entity.setRemark(request.getRemark());
        entity.setOperator(operator);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        promptMapper.insert(entity);
        return toVO(entity, dictNames());
    }

    @Transactional
    @Override
    public AiPromptVO update(Long id, AiPromptSaveRequest request, String operator) {
        BizAiPrompt entity = get(id);
        if (!BizAiPrompt.STATUS_DRAFT.equals(entity.getStatus())) {
            throw new BizException("仅草稿版本可编辑，已发布或已归档版本请复制为新版本");
        }
        validateTemplate(entity.getScene(), entity.getVariant(), request.getUserTemplate());
        entity.setSystemPrompt(request.getSystemPrompt());
        entity.setUserTemplate(request.getUserTemplate());
        entity.setRemark(request.getRemark());
        entity.setOperator(operator);
        entity.setUpdateTime(LocalDateTime.now());
        promptMapper.updateById(entity);
        return toVO(entity, dictNames());
    }

    @Transactional
    @Override
    public AiPromptVO publish(Long id, String operator) {
        BizAiPrompt entity = get(id);
        if (!BizAiPrompt.STATUS_DRAFT.equals(entity.getStatus())) {
            throw new BizException("仅草稿版本可发布");
        }
        validateTemplate(entity.getScene(), entity.getVariant(), entity.getUserTemplate());
        LocalDateTime now = LocalDateTime.now();
        List<BizAiPrompt> published = promptMapper.selectList(new LambdaQueryWrapper<BizAiPrompt>()
                .eq(BizAiPrompt::getScene, entity.getScene())
                .eq(BizAiPrompt::getVariant, entity.getVariant())
                .eq(BizAiPrompt::getStatus, BizAiPrompt.STATUS_PUBLISHED));
        for (BizAiPrompt old : published) {
            old.setStatus(BizAiPrompt.STATUS_ARCHIVED);
            old.setUpdateTime(now);
            promptMapper.updateById(old);
        }
        entity.setStatus(BizAiPrompt.STATUS_PUBLISHED);
        entity.setPublishTime(now);
        entity.setOperator(operator);
        entity.setUpdateTime(now);
        promptMapper.updateById(entity);
        return toVO(entity, dictNames());
    }

    @Transactional
    @Override
    public AiPromptVO copy(Long id, String operator) {
        BizAiPrompt source = get(id);
        LocalDateTime now = LocalDateTime.now();
        BizAiPrompt entity = new BizAiPrompt();
        entity.setScene(source.getScene());
        entity.setVariant(source.getVariant());
        entity.setVersion(nextVersion(source.getScene(), source.getVariant()));
        entity.setSystemPrompt(source.getSystemPrompt());
        entity.setUserTemplate(source.getUserTemplate());
        entity.setVariables(source.getVariables());
        entity.setStatus(BizAiPrompt.STATUS_DRAFT);
        entity.setBuiltin(0);
        entity.setRemark("复制自 v" + source.getVersion());
        entity.setOperator(operator);
        entity.setCreateTime(now);
        entity.setUpdateTime(now);
        promptMapper.insert(entity);
        return toVO(entity, dictNames());
    }

    @Transactional
    @Override
    public void deleteDraft(Long id) {
        BizAiPrompt entity = get(id);
        if (!BizAiPrompt.STATUS_DRAFT.equals(entity.getStatus())) {
            throw new BizException("仅草稿版本可删除");
        }
        promptMapper.deleteById(id);
    }

    @Override
    public ResolvedPrompt resolve(String scene, String variant) {
        BizAiPrompt row = promptMapper.selectList(new LambdaQueryWrapper<BizAiPrompt>()
                        .eq(BizAiPrompt::getScene, scene)
                        .eq(BizAiPrompt::getVariant, variant)
                        .eq(BizAiPrompt::getStatus, BizAiPrompt.STATUS_PUBLISHED)
                        .orderByDesc(BizAiPrompt::getVersion)
                        .last("limit 1"))
                .stream().findFirst().orElse(null);
        if (row != null) {
            return new ResolvedPrompt(row.getId(), row.getVersion(), row.getSystemPrompt(),
                    row.getUserTemplate(), false);
        }
        AiPromptDefaults.DefaultPrompt fallback = AiPromptDefaults.find(scene, variant);
        if (fallback == null) {
            throw new BizException("场景提示词未纳管：" + scene + "/" + variant);
        }
        log.warn("场景提示词无已发布版本，回落内置默认：scene={} variant={}", scene, variant);
        return new ResolvedPrompt(null, 0, fallback.system(), fallback.userTemplate(), true);
    }

    @Override
    public String systemPrompt(String scene, String variant) {
        return resolve(scene, variant).system();
    }

    @Override
    public String userPrompt(String scene, String variant, Map<String, String> variables) {
        return render(resolve(scene, variant).userTemplate(), variables);
    }

    @Override
    public String render(String template, Map<String, String> variables) {
        String source = template == null ? "" : template;
        Map<String, String> values = variables == null ? Map.of() : variables;
        Matcher matcher = PLACEHOLDER.matcher(source);
        StringBuilder result = new StringBuilder();
        while (matcher.find()) {
            String name = matcher.group(1);
            String value = values.get(name);
            if (value == null) {
                log.warn("提示词模板变量未提供，按空值处理：{}", name);
                value = "";
            }
            matcher.appendReplacement(result, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(result);
        return result.toString();
    }

    private void validateTemplate(String scene, String variant, String userTemplate) {
        Set<String> required = new LinkedHashSet<>(AiPromptDefaults.variables(scene, variant));
        Set<String> actual = placeholders(userTemplate);
        List<String> missing = required.stream().filter(item -> !actual.contains(item)).sorted().toList();
        if (!missing.isEmpty()) {
            throw new BizException("用户模板缺少必需占位符："
                    + String.join("、", missing.stream().map(item -> "{{" + item + "}}").toList()));
        }
        List<String> unknown = actual.stream().filter(item -> !required.contains(item)).sorted().toList();
        if (!unknown.isEmpty()) {
            throw new BizException("用户模板存在未声明占位符："
                    + String.join("、", unknown.stream().map(item -> "{{" + item + "}}").toList()));
        }
    }

    private Set<String> placeholders(String template) {
        Set<String> names = new LinkedHashSet<>();
        if (template == null) {
            return names;
        }
        Matcher matcher = PLACEHOLDER.matcher(template);
        while (matcher.find()) {
            names.add(matcher.group(1));
        }
        return names;
    }

    private int nextVersion(String scene, String variant) {
        BizAiPrompt latest = promptMapper.selectList(new LambdaQueryWrapper<BizAiPrompt>()
                        .eq(BizAiPrompt::getScene, scene)
                        .eq(BizAiPrompt::getVariant, variant)
                        .orderByDesc(BizAiPrompt::getVersion)
                        .last("limit 1"))
                .stream().findFirst().orElse(null);
        int version = latest == null || latest.getVersion() == null ? 1 : latest.getVersion() + 1;
        if (version > MAX_VERSION) {
            throw new BizException("提示词版本号已超过上限 " + MAX_VERSION);
        }
        return version;
    }

    private BizAiPrompt get(Long id) {
        BizAiPrompt entity = id == null ? null : promptMapper.selectById(id);
        if (entity == null) {
            throw new BizException("提示词版本不存在");
        }
        return entity;
    }

    private AiPromptVO toVO(BizAiPrompt entity, DictNames names) {
        AiPromptVO vo = new AiPromptVO();
        vo.setId(entity.getId());
        vo.setScene(entity.getScene());
        vo.setSceneName(names.scenes().getOrDefault(entity.getScene(), entity.getScene()));
        vo.setVariant(entity.getVariant());
        vo.setVariantName(names.variants().getOrDefault(entity.getVariant(), entity.getVariant()));
        vo.setVersion(entity.getVersion());
        vo.setSystemPrompt(entity.getSystemPrompt());
        vo.setUserTemplate(entity.getUserTemplate());
        vo.setVariables(entity.getVariables());
        vo.setStatus(entity.getStatus());
        vo.setStatusName(names.statuses().getOrDefault(entity.getStatus(), entity.getStatus()));
        vo.setBuiltin(entity.getBuiltin() != null && entity.getBuiltin() == 1);
        vo.setEffective(BizAiPrompt.STATUS_PUBLISHED.equals(entity.getStatus()));
        vo.setRemark(entity.getRemark());
        vo.setOperator(entity.getOperator());
        vo.setPublishTime(entity.getPublishTime());
        vo.setCreateTime(entity.getCreateTime());
        vo.setUpdateTime(entity.getUpdateTime());
        return vo;
    }

    private DictNames dictNames() {
        Map<String, String> scenes = new HashMap<>();
        Map<String, String> statuses = new HashMap<>();
        Map<String, String> variants = new HashMap<>();
        List<SysDictItem> items = dictItemMapper.selectList(new LambdaQueryWrapper<SysDictItem>()
                .in(SysDictItem::getTypeCode, List.of(DICT_SCENE, DICT_STATUS, DICT_VARIANT)));
        for (SysDictItem item : items) {
            if (item.getCode() == null || item.getName() == null) {
                continue;
            }
            switch (item.getTypeCode()) {
                case DICT_SCENE -> scenes.put(item.getCode(), item.getName());
                case DICT_STATUS -> statuses.put(item.getCode(), item.getName());
                case DICT_VARIANT -> variants.put(item.getCode(), item.getName());
                default -> {
                }
            }
        }
        return new DictNames(scenes, statuses, variants);
    }

    private String trim(String value) {
        return value == null ? "" : value.trim();
    }


    private record DictNames(Map<String, String> scenes, Map<String, String> statuses,
                             Map<String, String> variants) {
    }
}
