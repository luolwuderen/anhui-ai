package cn.com.css.biz.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * 场景供应商覆盖：providerCode 为空表示跟随全局默认。
 */
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AiSceneRouteVO {

    private String scene;
    private String providerCode;
}
