package cn.com.css.biz.controller;

import cn.com.css.auth.CurrentUserHolder;
import cn.com.css.biz.dto.KbContentRequest;
import cn.com.css.biz.dto.KbCreateLibRequest;
import cn.com.css.biz.dto.KbLibStatusRequest;
import cn.com.css.biz.dto.KbUpdateLibRequest;
import cn.com.css.biz.dto.KbReindexVO;
import cn.com.css.biz.dto.KbSearchBatchRequest;
import cn.com.css.biz.dto.KbSearchBatchVO;
import cn.com.css.biz.dto.KbSearchCacheStatsVO;
import cn.com.css.biz.dto.KbSearchResultVO;
import cn.com.css.biz.dto.KbSliceStrategyRequest;
import cn.com.css.biz.dto.SlicePreviewRequest;
import cn.com.css.biz.dto.SlicePreviewVO;
import cn.com.css.biz.dto.SliceStrategyVO;
import cn.com.css.biz.entity.BizKbDoc;
import cn.com.css.biz.entity.BizKbLib;
import cn.com.css.biz.service.KbService;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/kb")
@RequiredArgsConstructor
public class KbController {

    private final KbService kbService;

    @GetMapping("/libs")
    @PreAuthorize("hasAuthority('kb:list')")
    public Result<List<BizKbLib>> libs() {
        return Result.ok(kbService.libs());
    }

    @PostMapping("/libs")
    @AuditLog(module = "知识库", action = "新建知识库")
    @PreAuthorize("hasAuthority('kb:create')")
    public Result<BizKbLib> createLib(@Valid @RequestBody KbCreateLibRequest request) {
        return Result.ok(kbService.createLib(request));
    }

    @PutMapping("/libs/{id}")
    @AuditLog(module = "知识库", action = "编辑知识库")
    @PreAuthorize("hasAuthority('kb:update')")
    public Result<BizKbLib> updateLib(@PathVariable Long id, @Valid @RequestBody KbUpdateLibRequest request) {
        return Result.ok(kbService.updateLib(id, request));
    }

    @PutMapping("/libs/{id}/status")
    @AuditLog(module = "知识库", action = "变更知识库状态")
    @PreAuthorize("hasAuthority('kb:update')")
    public Result<BizKbLib> updateLibStatus(@PathVariable Long id, @RequestBody KbLibStatusRequest request) {
        return Result.ok(kbService.updateStatus(id, request == null ? null : request.getStatus()));
    }

    @GetMapping("/docs")
    @PreAuthorize("hasAuthority('kb:list')")
    public Result<List<BizKbDoc>> docs(@RequestParam(required = false) Long libId,
                                       @RequestParam(required = false) String keyword,
                                       @RequestParam(required = false) String status) {
        return Result.ok(kbService.docs(libId, keyword, status));
    }

    @PostMapping("/docs/upload")
    @AuditLog(module = "知识库", action = "上传知识库文件")
    @PreAuthorize("hasAuthority('kb:upload')")
    public Result<BizKbDoc> upload(@RequestParam Long libId, @RequestParam("file") MultipartFile file) {
        return Result.ok(kbService.upload(libId, file, CurrentUserHolder.get().getRealName()));
    }

    @PostMapping("/docs/{id}/index")
    @AuditLog(module = "知识库", action = "重建索引")
    @PreAuthorize("hasAuthority('kb:index')")
    public Result<BizKbDoc> index(@PathVariable Long id) {
        return Result.ok(kbService.index(id));
    }

    /** 回填文档正文（解析服务或运维导入），写入后需再执行重建索引生效 */
    @PutMapping("/docs/{id}/content")
    @AuditLog(module = "知识库", action = "回填文档正文")
    @PreAuthorize("hasAuthority('kb:index')")
    public Result<BizKbDoc> saveContent(@PathVariable Long id, @Valid @RequestBody KbContentRequest request) {
        return Result.ok(kbService.saveContent(id, request.getContent()));
    }

    @DeleteMapping("/docs/{id}")
    @AuditLog(module = "知识库", action = "删除知识库文件")
    @PreAuthorize("hasAuthority('kb:delete')")
    public Result<Void> delete(@PathVariable Long id) {
        kbService.deleteDoc(id);
        return Result.ok();
    }

    @GetMapping("/search")
    @PreAuthorize("hasAuthority('kb:list')")
    public Result<List<KbSearchResultVO>> search(@RequestParam String query,
                                                 @RequestParam(required = false) Long libId,
                                                 @RequestParam(required = false) Integer topK) {
        return Result.ok(kbService.search(query, libId, topK));
    }

    /** 批量检索（T11-05）：重复查询去重合并，未命中缓存合并向量化，只读不写审计 */
    @PostMapping("/search/batch")
    @PreAuthorize("hasAuthority('kb:list')")
    public Result<KbSearchBatchVO> searchBatch(@RequestBody KbSearchBatchRequest request) {
        return Result.ok(kbService.searchBatch(request));
    }

    /** 检索缓存看板（T11-05）：只读展示两级缓存规模与命中统计 */
    @GetMapping("/search-cache/stats")
    @PreAuthorize("hasAuthority('kb:list')")
    public Result<KbSearchCacheStatsVO> cacheStats() {
        return Result.ok(kbService.cacheStats());
    }

    /** 清理检索缓存（T11-05）：写操作留痕，供索引异常时人工兜底 */
    @PostMapping("/search-cache/clear")
    @AuditLog(module = "知识库", action = "清理检索缓存")
    @PreAuthorize("hasAuthority('kb:index')")
    public Result<Integer> clearCache() {
        return Result.ok(kbService.clearCache());
    }

    /** 当前生效切片策略（T11-04）：参数在系统参数页修改，此处只读展示 */
    @GetMapping("/slice-strategy")
    @PreAuthorize("hasAuthority('kb:list')")
    public Result<SliceStrategyVO> sliceStrategy() {
        return Result.ok(kbService.sliceStrategy());
    }

    /** 切片试算（T11-04）：按文档或粘贴正文预览，不落库、不写审计 */
    @PostMapping("/slice-preview")
    @PreAuthorize("hasAuthority('kb:list')")
    public Result<SlicePreviewVO> preview(@RequestBody SlicePreviewRequest request) {
        return Result.ok(kbService.preview(request));
    }

    /** 修改知识库级切片策略（内置预设 / 自定义），保存后可再触发重建 */
    @PutMapping("/libs/{id}/slice-strategy")
    @AuditLog(module = "知识库", action = "修改切片策略")
    @PreAuthorize("hasAuthority('kb:index')")
    public Result<BizKbLib> updateSliceStrategy(@PathVariable Long id,
                                                @RequestBody KbSliceStrategyRequest request) {
        return Result.ok(kbService.updateSliceStrategy(id, request));
    }

    /** 按知识库批量重建切片（T11-04）：逐文档重建并留痕 */
    @PostMapping("/libs/{id}/reindex")
    @AuditLog(module = "知识库", action = "按切片策略批量重建")
    @PreAuthorize("hasAuthority('kb:index')")
    public Result<KbReindexVO> reindex(@PathVariable Long id) {
        return Result.ok(kbService.reindexLib(id));
    }
}
