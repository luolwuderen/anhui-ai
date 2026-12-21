package cn.com.css.biz.service.impl;

import cn.com.css.biz.ai.component.DocumentParseClient;
import cn.com.css.biz.dto.DocClassifyVO;
import cn.com.css.biz.dto.DocumentParseResult;
import cn.com.css.biz.dto.ParseCreateRequest;
import cn.com.css.biz.dto.ParseStatsVO;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizParseLog;
import cn.com.css.biz.entity.BizParseTask;
import cn.com.css.biz.entity.BizProject;
import cn.com.css.biz.mapper.BizParseLogMapper;
import cn.com.css.biz.mapper.BizParseTaskMapper;
import cn.com.css.biz.mapper.BizProjectMapper;
import cn.com.css.biz.queue.ResourceQueueService;
import cn.com.css.biz.service.DocClassifyService;
import cn.com.css.biz.service.KbService;
import cn.com.css.biz.service.ParseService;
import cn.com.css.common.api.PageQuery;
import cn.com.css.common.api.PageResult;
import cn.com.css.common.exception.BizException;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;

/**
 * {@link ParseService} 的默认实现。
 */
@Service
@RequiredArgsConstructor
public class ParseServiceImpl implements ParseService {

    private static final Logger log = LoggerFactory.getLogger(ParseService.class);

    private final BizParseTaskMapper parseTaskMapper;
    private final BizParseLogMapper parseLogMapper;
    private final BizProjectMapper projectMapper;
    private final DocClassifyService docClassifyService;
    private final DocumentParseClient parseClient;
    private final KbService kbService;
    private final ResourceQueueService queueService;

    private static final java.util.Set<String> DOC_TYPES =
            java.util.Set.of("IMPLEMENT_PLAN", "FINANCE_REPORT", "LEGAL_OPINION", "OTHER");

    @Override
    public PageResult<BizParseTask> page(PageQuery query, String keyword, String status, String parseRoute) {
        Page<BizParseTask> page = new Page<>(query.safePageNum(), query.safePageSize());
        LambdaQueryWrapper<BizParseTask> wrapper = new LambdaQueryWrapper<BizParseTask>()
                .eq(status != null && !status.isBlank(), BizParseTask::getStatus, status)
                .eq(parseRoute != null && !parseRoute.isBlank(), BizParseTask::getParseRoute, parseRoute)
                .and(keyword != null && !keyword.isBlank(), w -> w
                        .like(BizParseTask::getProjectName, keyword)
                        .or()
                        .like(BizParseTask::getFileName, keyword))
                .orderByDesc(BizParseTask::getCreateTime)
                .orderByDesc(BizParseTask::getId);
        IPage<BizParseTask> result = parseTaskMapper.selectPage(page, wrapper);
        return PageResult.of(result.getTotal(), result.getRecords());
    }

    @Override
    public ParseStatsVO stats() {
        List<BizParseTask> tasks = parseTaskMapper.selectList(new LambdaQueryWrapper<>());
        ParseStatsVO vo = new ParseStatsVO();
        vo.setTotal(tasks.size());
        vo.setSuccess(tasks.stream().filter(item -> BizParseTask.STATUS_SUCCESS.equals(item.getStatus())).count());
        vo.setFailed(tasks.stream().filter(item -> BizParseTask.STATUS_FAILED.equals(item.getStatus())).count());
        vo.setRunning(tasks.stream().filter(item -> BizParseTask.STATUS_PARSING.equals(item.getStatus())
                || BizParseTask.STATUS_PENDING.equals(item.getStatus())).count());
        vo.setSuccessRate(vo.getTotal() == 0 ? 0 : (double) vo.getSuccess() / vo.getTotal());
        vo.setAvgElapsedMs((long) tasks.stream()
                .filter(item -> BizParseTask.STATUS_SUCCESS.equals(item.getStatus()))
                .mapToInt(BizParseTask::getElapsedMs)
                .average()
                .orElse(0));
        vo.setStampTotal(tasks.stream().mapToLong(item -> item.getStampCount() == null ? 0 : item.getStampCount()).sum());
        return vo;
    }

    @Override
    public List<BizParseLog> logs(Long taskId) {
        return parseLogMapper.selectList(new LambdaQueryWrapper<BizParseLog>()
                .eq(BizParseLog::getParseTaskId, taskId)
                .orderByAsc(BizParseLog::getId));
    }

    @Transactional
    @Override
    public BizParseTask create(ParseCreateRequest request) {
        BizProject project = projectMapper.selectById(request.getProjectId());
        if (project == null) {
            throw new BizException("项目不存在或已删除");
        }
        BizParseTask task = new BizParseTask();
        task.setProjectId(project.getId());
        task.setProjectName(project.getProjectName());
        task.setFileName(request.getFileName());
        task.setFileUrl(request.getFileUrl());
        task.setFileType(fileType(request.getFileName()));
        task.setParseRoute(route(request.getFileName()));
        task.setStatus(BizParseTask.STATUS_PENDING);
        task.setPageCount(0);
        task.setTableCount(0);
        task.setStampCount(0);
        task.setTextLength(0);
        task.setElapsedMs(0);
        task.setRetryCount(0);
        task.setCreateTime(LocalDateTime.now());
        parseTaskMapper.insert(task);
        writeLog(task.getId(), "INFO", "解析任务已提交，等待调度（路由 " + task.getParseRoute() + "）");
        return task;
    }

    @Transactional
    @Override
    public BizParseTask execute(Long id) {
        BizParseTask task = parseTaskMapper.selectById(id);
        if (task == null) {
            throw new BizException("解析任务不存在");
        }
        if (BizParseTask.STATUS_SUCCESS.equals(task.getStatus())) {
            throw new BizException("该材料已解析完成，无需重复解析");
        }
        boolean retry = BizParseTask.STATUS_FAILED.equals(task.getStatus());
        return queueService.execute(ResourceQueueService.TYPE_PARSE, () -> doExecute(task, retry));
    }

    /**
     * 执行 / 重试解析：接入真实解析服务则走真实 OCR/版面/表格/印章，否则本地兜底并标注；失败任务重试后成功。
     */
    private BizParseTask doExecute(BizParseTask task, boolean retry) {
        Long id = task.getId();
        writeLog(id, "INFO", retry ? "重新提交解析，任务排队中" : "开始解析，路由 " + task.getParseRoute());
        task.setStatus(BizParseTask.STATUS_PARSING);
        parseTaskMapper.updateById(task);

        long started = System.currentTimeMillis();
        boolean configured = parseClient.isConfigured();
        boolean hasFile = hasText(task.getFileUrl());
        DocumentParseResult real = null;
        String realError = null;
        if (configured && hasFile) {
            try {
                real = parseClient.parse(task.getFileUrl(), task.getFileName(),
                        task.getFileType(), task.getParseRoute());
            } catch (RuntimeException e) {
                log.warn("解析任务 {} 真实解析失败，降级本地兜底：{}", id, e.getMessage());
                realError = e.getMessage();
            }
        }
        int elapsed = (int) (System.currentTimeMillis() - started);

        task.setStatus(BizParseTask.STATUS_SUCCESS);
        task.setFailReason(null);
        task.setRetryCount((task.getRetryCount() == null ? 0 : task.getRetryCount()) + (retry ? 1 : 0));
        task.setFinishTime(LocalDateTime.now());
        if (real != null) {
            applyRealResult(task, real, elapsed);
            writeLog(id, "OK", "真实解析完成：共 " + nz(task.getPageCount()) + " 页，表格 "
                    + nz(task.getTableCount()) + " 张，印章 " + nz(task.getStampCount())
                    + " 处，置信度 " + task.getConfidence() + "（来源：真实解析服务）");
        } else {
            String reason = !configured ? "未接入真实解析服务（app.ai.parse.base-url 为空）"
                    : !hasFile ? "未提供文件地址（file_url），无法执行真实解析"
                    : "真实解析服务调用失败：" + realError;
            applyLocalFallback(task, elapsed);
            writeLog(id, "WARN", "本地兜底：" + reason + "，统计为本地模拟，非真实 OCR/版面/表格/印章");
        }
        parseTaskMapper.updateById(task);

        DocClassifyVO classify = docClassifyService.classify(task.getFileName(), null);
        task.setDocType(classify.getDocType());
        task.setDocTypeConfidence(classify.getConfidence());
        task.setClassifyMethod(classify.getMethod());
        parseTaskMapper.updateById(task);
        writeLog(id, "OK", "材料分类完成：" + classify.getDocTypeName() + "（置信度 " + classify.getConfidence()
                + "，来源 " + classify.getMethod() + (classify.isManualRequired() ? "，待人工确认材料类型" : "") + "）");
        if (real != null) {
            backfillKnowledgeBase(task, real);
        }
        return task;
    }

    /**
     * 解析产物回填知识库（打通 ParseService → KbService）：仅真实解析且带正文时回填，
     * 本地兜底没有正文故不回填；回填异常只记日志，不影响解析结果。
     */
    private void backfillKnowledgeBase(BizParseTask task, DocumentParseResult result) {
        if (result.getText() == null || result.getText().isBlank()) {
            writeLog(task.getId(), "WARN", "真实解析结果未包含正文，跳过知识库回填");
            return;
        }
        try {
            BizKbDoc doc = kbService.backfillFromParse(task.getFileName(), result.getPageCount(),
                    result.getText(), task.getProjectId());
            writeLog(task.getId(), "OK", "解析产物已回填知识库《" + doc.getDocName() + "》，切片 "
                    + nz(doc.getChunkCount()) + " 段（来源 " + doc.getSliceSource()
                    + "，索引方式 " + doc.getIndexMethod() + "）");
        } catch (RuntimeException e) {
            log.warn("解析任务 {} 回填知识库失败：{}", task.getId(), e.getMessage());
            writeLog(task.getId(), "WARN", "解析产物回填知识库失败：" + e.getMessage() + "，不影响解析结果");
        }
    }

    /** 真实解析结果映射到任务字段（T04-03/04/05/06/07） */
    private void applyRealResult(BizParseTask task, DocumentParseResult result, int elapsed) {
        task.setPageCount(nz(result.getPageCount()));
        task.setTableCount(nz(result.getTableCount()));
        task.setStampCount(nz(result.getStampCount()));
        task.setTextLength(nz(result.getTextLength()));
        task.setConfidence(confidence(result.getConfidence()));
        task.setParseMethod(BizParseTask.METHOD_REAL);
        task.setResultJson(result.getRawJson());
        task.setElapsedMs(elapsed);
    }

    /** 本地兜底：保留演示统计但置信度取中性值并标注非真实（禁止伪造模型输出） */
    private void applyLocalFallback(BizParseTask task, int elapsed) {
        int seed = Math.abs(task.getFileName().hashCode());
        int pages = 10 + seed % 40;
        task.setPageCount(pages);
        task.setTableCount(seed % 15);
        task.setStampCount(seed % 4);
        task.setTextLength(pages * 1200 + seed % 2000);
        task.setConfidence(BigDecimal.valueOf(0.50).setScale(4, RoundingMode.HALF_UP));
        task.setParseMethod(BizParseTask.METHOD_LOCAL);
        task.setResultJson(null);
        task.setElapsedMs(elapsed);
    }

    private BigDecimal confidence(BigDecimal raw) {
        if (raw == null) {
            return BigDecimal.valueOf(0.50).setScale(4, RoundingMode.HALF_UP);
        }
        double clamped = Math.max(0.0, Math.min(1.0, raw.doubleValue()));
        return BigDecimal.valueOf(clamped).setScale(4, RoundingMode.HALF_UP);
    }

    private int nz(Integer value) {
        return value == null ? 0 : value;
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    @Transactional
    @Override
    public BizParseTask correctDocType(Long id, String docType) {
        BizParseTask task = parseTaskMapper.selectById(id);
        if (task == null) {
            throw new BizException("解析任务不存在");
        }
        String type = docType == null ? "" : docType.trim().toUpperCase();
        if (!DOC_TYPES.contains(type)) {
            throw new BizException("材料类型不合法，可选 IMPLEMENT_PLAN / FINANCE_REPORT / LEGAL_OPINION / OTHER");
        }
        task.setDocType(type);
        task.setDocTypeConfidence(BigDecimal.ONE);
        task.setClassifyMethod("MANUAL");
        parseTaskMapper.updateById(task);
        writeLog(id, "OK", "人工纠正材料类型为 " + type);
        return task;
    }

    private void writeLog(Long taskId, String level, String content) {
        BizParseLog log = new BizParseLog();
        log.setParseTaskId(taskId);
        log.setLevel(level);
        log.setContent(content);
        log.setCreateTime(LocalDateTime.now());
        parseLogMapper.insert(log);
    }

    private String fileType(String fileName) {
        String lower = fileName.toLowerCase();
        if (lower.endsWith(".docx") || lower.endsWith(".doc")) {
            return "DOCX";
        }
        if (lower.endsWith(".xlsx") || lower.endsWith(".xls")) {
            return "XLSX";
        }
        if (lower.endsWith(".ofd")) {
            return "OFD";
        }
        if (lower.matches(".*\\.(png|jpg|jpeg|tif|tiff|bmp)$")) {
            return "IMAGE";
        }
        return "PDF";
    }

    private String route(String fileName) {
        String type = fileType(fileName);
        if ("PDF".equals(type)) {
            return fileName.contains("扫描件") || fileName.contains("批复") ? "OCR" : "TEXT_LAYER";
        }
        return type;
    }
}
