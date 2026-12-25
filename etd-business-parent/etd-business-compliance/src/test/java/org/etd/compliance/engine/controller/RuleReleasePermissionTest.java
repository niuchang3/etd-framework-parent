package org.etd.compliance.engine.controller;

import com.etd.framework.starter.client.core.permission.PermissionChecker;
import java.lang.reflect.Method;
import org.etd.common.permission.constant.CompliancePermissionCode;
import org.etd.compliance.engine.controller.dto.CreateReleaseDTO;
import org.etd.compliance.engine.controller.dto.PolicyReviewDTO;
import org.etd.compliance.engine.controller.dto.ReleaseTransitionDTO;
import org.etd.framework.common.core.constants.PermissionAction;
import org.etd.framework.common.core.constants.PermissionCode;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.access.expression.method.MethodSecurityExpressionOperations;
import org.springframework.security.core.Authentication;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerMapping;

/** 使用实际 MVC 权限解析器，验证扫描、预检和发布权限互相独立。 */
class RuleReleasePermissionTest {
    private final PermissionChecker checker = new PermissionChecker();

    @Test
    void engineAndReadPermissionsDoNotGrantPublishing() throws Exception {
        String engine = PermissionCode.createAuthority(CompliancePermissionCode.COMPLIANCE_ENGINE, PermissionAction.WRITE);
        String read = PermissionCode.createAuthority(CompliancePermissionCode.COMPLIANCE_RELEASE, PermissionAction.READ);
        String write = PermissionCode.createAuthority(CompliancePermissionCode.COMPLIANCE_RELEASE, PermissionAction.WRITE);
        RuleReleaseController controller = Mockito.mock(RuleReleaseController.class);
        Method list = RuleReleaseController.class.getMethod("list");
        Assertions.assertFalse(allowed(controller, list, "GET", engine));
        Assertions.assertTrue(allowed(controller, list, "GET", read));
        Method create = RuleReleaseController.class.getMethod("create", CreateReleaseDTO.class);
        Method change = RuleReleaseController.class.getMethod("transition", String.class, ReleaseTransitionDTO.class);
        for (Method action : new Method[]{create, change}) {
            Assertions.assertFalse(allowed(controller, action, "POST", engine));
            Assertions.assertFalse(allowed(controller, action, "POST", read));
            Assertions.assertTrue(allowed(controller, action, "POST", write));
        }
    }

    @Test
    void engineReadersCanInspectButCannotReload() throws Exception {
        String read = PermissionCode.createAuthority(CompliancePermissionCode.COMPLIANCE_ENGINE, PermissionAction.READ);
        ComplianceEngineController controller = Mockito.mock(ComplianceEngineController.class);
        Method preview = ComplianceEngineController.class.getMethod("validateRules");
        Method reload = ComplianceEngineController.class.getMethod("reload");
        Assertions.assertTrue(allowed(controller, preview, "POST", read));
        Assertions.assertFalse(allowed(controller, reload, "POST", read));
    }

    @Test
    void policyReadersCannotStartChecksOrReviewChanges() throws Exception {
        String read = PermissionCode.createAuthority(CompliancePermissionCode.COMPLIANCE_ENGINE, PermissionAction.READ);
        String write = PermissionCode.createAuthority(CompliancePermissionCode.COMPLIANCE_ENGINE, PermissionAction.WRITE);
        PolicyMonitorController controller = Mockito.mock(PolicyMonitorController.class);
        Method detail = PolicyMonitorController.class.getMethod("getChange", Long.class);
        Method check = PolicyMonitorController.class.getMethod("checkPolicySources");
        Method review = PolicyMonitorController.class.getMethod("review", Long.class, PolicyReviewDTO.class);
        Assertions.assertTrue(allowed(controller, detail, "GET", read));
        Assertions.assertFalse(allowed(controller, check, "POST", read));
        Assertions.assertFalse(allowed(controller, review, "POST", read));
        Assertions.assertTrue(allowed(controller, review, "POST", write));
    }

    private boolean allowed(Object controller, Method method, String httpMethod, String authority) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setMethod(httpMethod);
        HandlerMethod mapping = new HandlerMethod(controller, method);
        request.setAttribute(HandlerMapping.BEST_MATCHING_HANDLER_ATTRIBUTE, mapping);
        MethodSecurityExpressionOperations root = Mockito.mock(MethodSecurityExpressionOperations.class);
        Authentication authentication = Mockito.mock(Authentication.class);
        Mockito.when(root.getThis()).thenReturn(controller);
        Mockito.when(root.getAuthentication()).thenReturn(authentication);
        Mockito.when(root.hasAuthority(authority)).thenReturn(true);
        RequestAttributes previous = RequestContextHolder.getRequestAttributes();
        ServletRequestAttributes current = new ServletRequestAttributes(request);
        try {
            RequestContextHolder.setRequestAttributes(current);
            return checker.check(root);
        } finally {
            RequestContextHolder.setRequestAttributes(previous);
        }
    }
}
