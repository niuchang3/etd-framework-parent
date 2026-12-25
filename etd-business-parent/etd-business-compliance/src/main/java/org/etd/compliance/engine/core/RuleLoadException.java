package org.etd.compliance.engine.core;

/** 仅捕获可定位的目录内容错误，数据库连接和程序异常仍交给统一异常处理。 */
public final class RuleLoadException extends RuntimeException {

    final String code;
    final String field;

    RuleLoadException(String code, String field, String message) {
        super(message);
        this.code = code;
        this.field = field;
    }
}
