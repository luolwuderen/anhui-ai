package cn.com.css.system.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 菜单导入预检结果：先看影响面，确认后再落库。
 */
@Data
public class MenuImportPreviewVO {

    /** 解析到的节点总数 */
    private int total;
    /** 将新增 */
    private int toCreate;
    /** 已存在将跳过 */
    private int skipped;
    /** 文件内冲突（权限标识、同级路由重复等） */
    private int conflict;
    private List<String> details = new ArrayList<>();
}
