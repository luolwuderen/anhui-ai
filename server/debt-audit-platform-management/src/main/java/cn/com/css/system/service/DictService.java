package cn.com.css.system.service;

import cn.com.css.system.dto.DictItemRequest;
import cn.com.css.system.dto.DictTypeRequest;
import cn.com.css.system.entity.SysDictItem;
import cn.com.css.system.entity.SysDictType;

import java.util.List;

public interface DictService {

    List<SysDictType> listTypes(String keyword);

    Long createType(DictTypeRequest request);

    void updateType(Long id, DictTypeRequest request);

    void deleteType(Long id);

    List<SysDictItem> listItems(String typeCode, String keyword);

    Long createItem(DictItemRequest request);

    void updateItem(Long id, DictItemRequest request);

    void deleteItem(Long id);
}
