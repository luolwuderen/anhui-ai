package cn.com.css.auth;

/**
 * 会话守卫：由业务模块实现，用于校验令牌对应会话是否有效、
 * 以及是否必须先完成首次登录改密。
 */
public interface SessionGuard {

    GuardResult check(Long userId, String tokenId);

    record GuardResult(State state, String message) {

        public enum State {
            OK,
            UNAUTHORIZED,
            PASSWORD_CHANGE_REQUIRED
        }

        public static GuardResult ok() {
            return new GuardResult(State.OK, null);
        }

        public static GuardResult unauthorized(String message) {
            return new GuardResult(State.UNAUTHORIZED, message);
        }

        public static GuardResult passwordChangeRequired(String message) {
            return new GuardResult(State.PASSWORD_CHANGE_REQUIRED, message);
        }
    }
}
