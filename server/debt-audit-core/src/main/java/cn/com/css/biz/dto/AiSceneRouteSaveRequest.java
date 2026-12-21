package cn.com.css.biz.dto;

import lombok.Data;

import java.util.List;

/**
 * 场景路由批量保存请求：providerCode 为空表示恢复跟随全局。
 */
@Data
public class AiSceneRouteSaveRequest {

    private List<AiSceneRouteVO> routes;
}
