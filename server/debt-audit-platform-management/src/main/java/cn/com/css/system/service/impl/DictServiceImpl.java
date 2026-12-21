package cn.com.css.system.service.impl;

import cn.com.css.common.exception.BizException;
import cn.com.css.system.dto.DictItemRequest;
import cn.com.css.system.dto.DictTypeRequest;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.entity.SysDictType;
import cn.com.css.system.mapper.SysDictItemMapper;
import cn.com.css.system.mapper.SysDictTypeMapper;
import cn.com.css.system.service.DictService;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class DictServiceImpl implements DictService {

    private final SysDictTypeMapper typeMapper;
    private final SysDictItemMapper itemMapper;

    @Override
    public List<SysDictType> listTypes(String keyword) {
        LambdaQueryWrapper<SysDictType> wrapper = new LambdaQueryWrapper<SysDictType>()
                .orderByAsc(SysDictType::getCode);
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(SysDictType::getCode, keyword)
                    .or().like(SysDictType::getName, keyword));
        }
        return typeMapper.selectListWithTenantFallback(wrapper);
    }

    @Transactional
    @Override
    public Long createType(DictTypeRequest request) {
        checkTypeCodeUnique(request.getCode(), null);
        SysDictType type = new SysDictType();
        type.setCode(request.getCode().trim());
        type.setName(request.getName().trim());
        type.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        typeMapper.insert(type);
        return type.getId();
    }

    @Transactional
    @Override
    public void updateType(Long id, DictTypeRequest request) {
        SysDictType type = requireType(id);
        String code = request.getCode().trim();
        if (!code.equals(type.getCode())) {
            checkTypeCodeUnique(code, id);
            Long items = itemMapper.selectCount(new LambdaQueryWrapper<SysDictItem>()
                    .eq(SysDictItem::getTypeCode, type.getCode()));
            if (items != null && items > 0) {
                throw new BizException("该字典分类下已有字典项，不可修改编码");
            }
            type.setCode(code);
        }
        type.setName(request.getName().trim());
        type.setStatus(request.getStatus() == null ? type.getStatus() : request.getStatus());
        typeMapper.updateById(type);
    }

    @Transactional
    @Override
    public void deleteType(Long id) {
        SysDictType type = requireType(id);
        Long items = itemMapper.selectCount(new LambdaQueryWrapper<SysDictItem>()
                .eq(SysDictItem::getTypeCode, type.getCode()));
        if (items != null && items > 0) {
            throw new BizException("请先删除该分类下的字典项");
        }
        typeMapper.deleteById(id);
    }

    @Override
    public List<SysDictItem> listItems(String typeCode, String keyword) {
        LambdaQueryWrapper<SysDictItem> wrapper = new LambdaQueryWrapper<SysDictItem>()
                .eq(SysDictItem::getTypeCode, typeCode)
                .orderByAsc(SysDictItem::getSort)
                .orderByAsc(SysDictItem::getId);
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(SysDictItem::getCode, keyword)
                    .or().like(SysDictItem::getName, keyword));
        }
        return itemMapper.selectListWithTenantFallback(wrapper);
    }

    @Transactional
    @Override
    public Long createItem(DictItemRequest request) {
        requireTypeByCode(request.getTypeCode());
        checkItemCodeUnique(request.getTypeCode(), request.getCode(), null);
        SysDictItem item = new SysDictItem();
        item.setTypeCode(request.getTypeCode());
        item.setCode(request.getCode().trim());
        item.setName(request.getName().trim());
        item.setSort(request.getSort() == null ? 0 : request.getSort());
        item.setStatus(request.getStatus() == null ? 1 : request.getStatus());
        item.setRemark(request.getRemark());
        itemMapper.insert(item);
        return item.getId();
    }

    @Transactional
    @Override
    public void updateItem(Long id, DictItemRequest request) {
        SysDictItem item = requireItem(id);
        checkItemCodeUnique(item.getTypeCode(), request.getCode(), id);
        item.setCode(request.getCode().trim());
        item.setName(request.getName().trim());
        item.setSort(request.getSort() == null ? item.getSort() : request.getSort());
        item.setStatus(request.getStatus() == null ? item.getStatus() : request.getStatus());
        item.setRemark(request.getRemark());
        itemMapper.updateById(item);
    }

    @Transactional
    @Override
    public void deleteItem(Long id) {
        requireItem(id);
        itemMapper.deleteById(id);
    }

    private SysDictType requireType(Long id) {
        SysDictType type = typeMapper.selectById(id);
        if (type == null) {
            throw new BizException("字典分类不存在");
        }
        return type;
    }

    private void requireTypeByCode(String code) {
        Long count = typeMapper.selectCount(new LambdaQueryWrapper<SysDictType>()
                .eq(SysDictType::getCode, code));
        if (count == null || count == 0) {
            throw new BizException("字典分类不存在");
        }
    }

    private SysDictItem requireItem(Long id) {
        SysDictItem item = itemMapper.selectById(id);
        if (item == null) {
            throw new BizException("字典项不存在");
        }
        return item;
    }

    private void checkTypeCodeUnique(String code, Long excludeId) {
        Long count = typeMapper.selectCount(new LambdaQueryWrapper<SysDictType>()
                .eq(SysDictType::getCode, code.trim())
                .ne(excludeId != null, SysDictType::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException("字典编码已存在");
        }
    }

    private void checkItemCodeUnique(String typeCode, String code, Long excludeId) {
        Long count = itemMapper.selectCount(new LambdaQueryWrapper<SysDictItem>()
                .eq(SysDictItem::getTypeCode, typeCode)
                .eq(SysDictItem::getCode, code.trim())
                .ne(excludeId != null, SysDictItem::getId, excludeId));
        if (count != null && count > 0) {
            throw new BizException("该分类下字典项编码已存在");
        }
    }
}
