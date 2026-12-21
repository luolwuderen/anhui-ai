package cn.com.css.system.dto;

import lombok.Data;

/**
 * 导入预检单行结果：落库前的逐行判定，供确认前复核。
 */
@Data
public class ImportPreviewRowVO {

    private int lineNo;
    private String username;
    private String realName;
    private String deptCode;
    private String phone;

    /** 判定结果文案：将新增 / 已存在跳过 / 部门编码不存在 / 手机号格式错误 / 必填项缺失 */
    private String result;

    /** 展示级别：ok 正常、skip 跳过、error 异常 */
    private String level;

    /** 明细说明 */
    private String message;
}
