package com.upcraft.crm.iam.access;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.SmartInitializingSingleton;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Fails closed (ADR-0012): the application refuses to start when any of its own web endpoints has none of the
 * three access markers ({@link RequiresAccess}, {@link AnyAuthenticated}, {@link PublicEndpoint}). Without this, a
 * controller written later and left unmarked would be open to every signed-in member. It does nothing when there
 * is no web layer (the provisioning command). Only endpoints of this application are checked; framework
 * endpoints such as the error page and the API documentation are not.
 */
@Slf4j
@Component
public class EndpointAccessGuard implements SmartInitializingSingleton {

    private static final String APPLICATION_PACKAGE_PREFIX = "com.upcraft.crm.";

    private final ObjectProvider<RequestMappingHandlerMapping> handlerMappings;

    /**
     * Creates the guard.
     *
     * @param handlerMappings the web layer's request mappings, absent when no web server is started
     */
    public EndpointAccessGuard(ObjectProvider<RequestMappingHandlerMapping> handlerMappings) {
        this.handlerMappings = handlerMappings;
    }

    /**
     * Runs once all beans exist and stops the start-up when an endpoint carries no access marker.
     */
    @Override
    public void afterSingletonsInstantiated() {
        List<String> unmarkedEndpoints = findUnmarkedEndpoints();
        if (!unmarkedEndpoints.isEmpty()) {
            throw new IllegalStateException("Endpoints without @RequiresAccess, @AnyAuthenticated or "
                    + "@PublicEndpoint: " + String.join(", ", unmarkedEndpoints));
        }
    }

    /**
     * Lists the application's web endpoints that carry no access marker, on the method or on its class.
     *
     * @return one "METHOD path (Class.method)" text per unmarked endpoint; empty when all are marked
     */
    public List<String> findUnmarkedEndpoints() {
        List<String> unmarkedEndpoints = new ArrayList<>();
        handlerMappings.orderedStream().forEach(handlerMapping -> {
            for (Map.Entry<RequestMappingInfo, HandlerMethod> mapped : handlerMapping.getHandlerMethods().entrySet()) {
                HandlerMethod handlerMethod = mapped.getValue();
                Class<?> controllerClass = handlerMethod.getBeanType();
                if (controllerClass.getName().startsWith(APPLICATION_PACKAGE_PREFIX)
                        && !hasAccessMarker(handlerMethod.getMethod(), controllerClass)) {
                    unmarkedEndpoints.add(mapped.getKey() + " (" + controllerClass.getSimpleName() + "."
                            + handlerMethod.getMethod().getName() + ")");
                }
            }
        });
        return unmarkedEndpoints;
    }

    /**
     * True when the method, or its controller class, carries one of the three markers.
     */
    private boolean hasAccessMarker(Method method, Class<?> controllerClass) {
        return AnnotatedElementUtils.hasAnnotation(method, RequiresAccess.class)
                || AnnotatedElementUtils.hasAnnotation(method, AnyAuthenticated.class)
                || AnnotatedElementUtils.hasAnnotation(method, PublicEndpoint.class)
                || AnnotatedElementUtils.hasAnnotation(controllerClass, RequiresAccess.class)
                || AnnotatedElementUtils.hasAnnotation(controllerClass, AnyAuthenticated.class)
                || AnnotatedElementUtils.hasAnnotation(controllerClass, PublicEndpoint.class);
    }
}
