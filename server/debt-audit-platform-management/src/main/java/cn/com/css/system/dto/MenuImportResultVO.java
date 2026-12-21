package cn.com.css.system.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

@Data
public class MenuImportResultVO {

    private int imported;
    private int skipped;
    private List<String> errors = new ArrayList<>();
}
