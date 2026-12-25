package org.etd.common.permission.constant;

/**
 * 合规扫描服务菜单权限码，由 UPMS 菜单管理与合规服务共同引用。
 */
public final class CompliancePermissionCode {

    /** 合规发动机工作台与规则管理菜单权限码。 */
    public static final String COMPLIANCE_ENGINE = "compliance:engine";

    /** 仅版本管理菜单授权的管理员可以核实、发布及回滚。 */
    public static final String COMPLIANCE_RELEASE = "compliance:release";

    private CompliancePermissionCode() {
    }
}
