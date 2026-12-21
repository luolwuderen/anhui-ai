package cn.com.css.system.service;

import cn.com.css.system.dto.CaptchaVO;

/**
 * 图形验证码：一次性使用、两分钟有效，内容仅保存在服务端。
 */
public interface CaptchaService {

    CaptchaVO generate();

    boolean validate(String key, String code);
}
