package cn.com.css.system.controller;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import cn.com.css.common.api.Result;
import cn.com.css.system.audit.annotation.AuditLog;
import cn.com.css.system.dto.DictItemRequest;
import cn.com.css.system.dto.DictTypeRequest;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.entity.SysDictType;
import cn.com.css.system.mapper.SysDictItemMapper;
import cn.com.css.system.service.DictService;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 字典查询：页面枚举值统一从这里获取，所有已登录用户可读；
 * 字典维护接口需 system:dict:* 权限点。
 */
@RestController
@RequestMapping("/api/system/dicts")
@RequiredArgsConstructor
public class DictController {

    private final SysDictItemMapper dictItemMapper;
    private final DictService dictService;

    @GetMapping("/{typeCode}")
    public Result<List<SysDictItem>> list(@PathVariable String typeCode) {
        return Result.ok(dictItemMapper.selectListWithTenantFallback(new LambdaQueryWrapper<SysDictItem>()
                .eq(SysDictItem::getTypeCode, typeCode)
                .eq(SysDictItem::getStatus, 1)
                .orderByAsc(SysDictItem::getSort)));
    }

    /**
     * 批量获取多个字典分类，按分类分组返回，避免页面多次请求。
     */
    @GetMapping("/batch")
    public Result<Map<String, List<SysDictItem>>> batch(@RequestParam String codes) {
        List<String> typeCodes = Arrays.stream(codes.split(","))
                .map(String::trim)
                .filter(code -> !code.isEmpty())
                .distinct()
                .toList();
        Map<String, List<SysDictItem>> result = new LinkedHashMap<>();
        typeCodes.forEach(code -> result.put(code, new ArrayList<>()));
        if (typeCodes.isEmpty()) {
            return Result.ok(result);
        }
        dictItemMapper.selectListWithTenantFallback(new LambdaQueryWrapper<SysDictItem>()
                        .in(SysDictItem::getTypeCode, typeCodes)
                        .eq(SysDictItem::getStatus, 1)
                        .orderByAsc(SysDictItem::getSort))
                .forEach(item -> result.computeIfAbsent(item.getTypeCode(), key -> new ArrayList<>()).add(item));
        return Result.ok(result);
    }

    @GetMapping("/types")
    @PreAuthorize("hasAuthority('system:dict:list')")
    public Result<List<SysDictType>> types(@RequestParam(required = false) String keyword) {
        return Result.ok(dictService.listTypes(keyword));
    }

    @PostMapping("/types")
    @AuditLog(module = "数据字典", action = "新建字典分类")
    @PreAuthorize("hasAuthority('system:dict:create')")
    public Result<Long> createType(@Valid @RequestBody DictTypeRequest request) {
        return Result.ok(dictService.createType(request));
    }

    @PutMapping("/types/{id}")
    @AuditLog(module = "数据字典", action = "修改字典分类")
    @PreAuthorize("hasAuthority('system:dict:update')")
    public Result<Void> updateType(@PathVariable Long id, @Valid @RequestBody DictTypeRequest request) {
        dictService.updateType(id, request);
        return Result.ok();
    }

    @DeleteMapping("/types/{id}")
    @AuditLog(module = "数据字典", action = "删除字典分类")
    @PreAuthorize("hasAuthority('system:dict:delete')")
    public Result<Void> deleteType(@PathVariable Long id) {
        dictService.deleteType(id);
        return Result.ok();
    }

    @GetMapping("/items")
    @PreAuthorize("hasAuthority('system:dict:list')")
    public Result<List<SysDictItem>> items(@RequestParam String typeCode,
                                           @RequestParam(required = false) String keyword) {
        return Result.ok(dictService.listItems(typeCode, keyword));
    }

    @PostMapping("/items")
    @AuditLog(module = "数据字典", action = "新建字典项")
    @PreAuthorize("hasAuthority('system:dict:create')")
    public Result<Long> createItem(@Valid @RequestBody DictItemRequest request) {
        return Result.ok(dictService.createItem(request));
    }

    @PutMapping("/items/{id}")
    @AuditLog(module = "数据字典", action = "修改字典项")
    @PreAuthorize("hasAuthority('system:dict:update')")
    public Result<Void> updateItem(@PathVariable Long id, @Valid @RequestBody DictItemRequest request) {
        dictService.updateItem(id, request);
        return Result.ok();
    }

    @DeleteMapping("/items/{id}")
    @AuditLog(module = "数据字典", action = "删除字典项")
    @PreAuthorize("hasAuthority('system:dict:delete')")
    public Result<Void> deleteItem(@PathVariable Long id) {
        dictService.deleteItem(id);
        return Result.ok();
    }
}
