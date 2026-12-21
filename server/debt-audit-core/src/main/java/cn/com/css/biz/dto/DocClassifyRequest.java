package cn.com.css.biz.dto;

import lombok.Data;

@Data
public class DocClassifyRequest {

    private String fileName;

    /** 可选：材料正文，未提供时仅按文件名关键词判定 */
    private String text;
}
