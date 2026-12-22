package cn.com.css.biz.service;

import cn.com.css.biz.dto.RegionTreeVO;

import java.util.List;

public interface RegionService {

    /** 启用状态的区划树。 */
    List<RegionTreeVO> tree();

    /** 区划编码及其全部下级编码；编码不存在时仅返回自身，保留调用方筛选口径。 */
    List<String> scopeCodes(String code);

    /** 当前编码及其全部祖先编码，用于判断审核人授权区划是否覆盖项目区划。 */
    List<String> ancestorCodes(String code);

    /** 区划编码范围内的名称，用于历史项目仅有名称字段时的兼容匹配。 */
    List<String> scopeNames(String code);

    /** 标准区划编码对应的名称；不存在返回 null。 */
    String nameOf(String code);

    /**
     * 将区划文本（标准名称、完整层级串或编码）解析为编码；
     * “市本级”等名称可结合项目编码前缀推断地市。
     */
    String resolveCode(String regionText, String projectCode);
}
