package cn.com.css.open.excepiton;

/**
 * 开放接口鉴权失败（T11-13）：统一按 401 返回，不区分「应用不存在 / 密钥错误 / 已停用」以免泄露。
 */
public class OpenApiUnauthorizedException extends RuntimeException {

    public OpenApiUnauthorizedException(String message) {
        super(message);
    }
}
