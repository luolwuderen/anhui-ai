package cn.com.css.system.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class ImportResultVO {

    private int success;
    /** 已存在或文件内重复，导入时跳过 */
    private int skipped;
    private int failed;
    private List<String> errors = new ArrayList<>();
}
