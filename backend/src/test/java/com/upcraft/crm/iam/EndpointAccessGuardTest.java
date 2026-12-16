package com.upcraft.crm.iam;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.support.StaticApplicationContext;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import com.upcraft.crm.iam.access.AccessLevel;
import com.upcraft.crm.iam.access.AnyAuthenticated;
import com.upcraft.crm.iam.access.EndpointAccessGuard;
import com.upcraft.crm.iam.access.PageCode;
import com.upcraft.crm.iam.access.PublicEndpoint;
import com.upcraft.crm.iam.access.RequiresAccess;
import com.upcraft.crm.iam.config.SecurityConfig;
import com.upcraft.crm.platform.tenancy.AbstractTenancyIntegrationTest;

/**
 * A-16: the start-up guard that makes a forgotten access marker impossible. The real application has no unmarked
 * endpoint (the context would not have started otherwise); a negative control proves the guard really reports one,
 * because a guard that never fails proves nothing.
 */
class EndpointAccessGuardTest extends AbstractTenancyIntegrationTest {

    @Autowired
    private EndpointAccessGuard endpointAccessGuard;

    @Autowired
    private ObjectProvider<RequestMappingHandlerMapping> handlerMappings;

    // The running application: every endpoint of ours carries one of the three markers.
    @Test
    void guard_whenRealApplicationIsChecked_findsNoUnmarkedEndpoint() {
        assertThat(endpointAccessGuard.findUnmarkedEndpoints()).isEmpty();
    }

    // Security finding 3: the paths open without a token and the @PublicEndpoint methods are the same set, both ways.
    @Test
    void publicPaths_whenComparedWithPublicEndpointMethods_areTheSameSet() {
        Set<String> markedPublicPaths = new HashSet<>();
        handlerMappings.orderedStream().forEach(handlerMapping -> handlerMapping.getHandlerMethods().forEach(
                (mappingInfo, handlerMethod) -> {
                    if (AnnotatedElementUtils.hasAnnotation(handlerMethod.getMethod(), PublicEndpoint.class)
                            || AnnotatedElementUtils.hasAnnotation(handlerMethod.getBeanType(), PublicEndpoint.class)) {
                        assertThat(mappingInfo.getMethodsCondition().getMethods())
                                .containsExactly(RequestMethod.POST);
                        markedPublicPaths.addAll(mappingInfo.getPathPatternsCondition().getPatternValues());
                    }
                }));

        assertThat(markedPublicPaths).containsExactlyInAnyOrderElementsOf(SecurityConfig.PUBLIC_POST_PATHS);
    }

    // Negative control: an endpoint without a marker is reported, marked ones are not.
    @Test
    void guard_whenAnEndpointHasNoMarker_reportsOnlyThatEndpoint() {
        EndpointAccessGuard probeGuard = buildGuardFor(UnmarkedProbe.class, MarkedProbe.class);

        assertThat(probeGuard.findUnmarkedEndpoints())
                .hasSize(1)
                .allSatisfy(unmarked -> assertThat(unmarked).contains("UnmarkedProbe.forgotten"));
    }

    /**
     * Builds a guard that looks at a small web layer made only of the given probe controllers.
     */
    private EndpointAccessGuard buildGuardFor(Class<?>... probeControllers) {
        StaticApplicationContext probeContext = new StaticApplicationContext();
        for (Class<?> probeController : probeControllers) {
            probeContext.registerSingleton(probeController.getSimpleName(), probeController);
        }
        probeContext.refresh();
        // Since Spring 6 a class needs @Controller to count as a handler; the probes must not carry it (the
        // application's component scan would pick them up), so this mapping accepts every probe bean.
        RequestMappingHandlerMapping probeMapping = new RequestMappingHandlerMapping() {
            @Override
            protected boolean isHandler(Class<?> beanType) {
                return true;
            }
        };
        probeMapping.setApplicationContext(probeContext);
        probeMapping.afterPropertiesSet();
        StaticListableBeanFactory probeBeanFactory = new StaticListableBeanFactory();
        probeBeanFactory.addBean("probeMapping", probeMapping);
        return new EndpointAccessGuard(probeBeanFactory.getBeanProvider(RequestMappingHandlerMapping.class));
    }

    /**
     * A controller that forgot its marker. Deliberately not a stereotype component, so the application's own
     * component scan never picks it up.
     */
    @RequestMapping("/probe/unmarked")
    static class UnmarkedProbe {

        /**
         * The endpoint without a marker.
         *
         * @return a fixed text
         */
        @GetMapping("/forgotten")
        public String forgotten() {
            return "x";
        }
    }

    /**
     * A controller whose three endpoints each carry one of the markers.
     */
    @RequestMapping("/probe/marked")
    static class MarkedProbe {

        /**
         * Needs a page right.
         *
         * @return a fixed text
         */
        @GetMapping("/page")
        @RequiresAccess(page = PageCode.LEADS, level = AccessLevel.READ)
        public String page() {
            return "x";
        }

        /**
         * Needs only a signed-in member.
         *
         * @return a fixed text
         */
        @GetMapping("/any")
        @AnyAuthenticated
        public String any() {
            return "x";
        }

        /**
         * Open to everyone.
         *
         * @return a fixed text
         */
        @GetMapping("/public")
        @PublicEndpoint
        public String open() {
            return "x";
        }
    }
}
