package cn.com.css.biz.rule;

/**
 * 表达式解析或求值失败：用于规则保存前的语法校验与测试反馈。
 */
public class ExpressionException extends RuntimeException {

    public ExpressionException(String message) {
        super(message);
    }
}
