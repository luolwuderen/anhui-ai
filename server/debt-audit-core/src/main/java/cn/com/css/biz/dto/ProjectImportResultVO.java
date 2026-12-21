package cn.com.css.biz.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class ProjectImportResultVO {

    private int imported;
    private int skipped;
    private List<String> skippedNames = new ArrayList<>();
}
