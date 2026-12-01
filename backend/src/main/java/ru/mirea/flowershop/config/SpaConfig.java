package ru.mirea.flowershop.config;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;
import org.springframework.web.servlet.resource.ResourceResolverChain;
import org.springframework.web.util.UrlPathHelper;

import java.util.List;
import java.util.Set;

@Configuration
public class SpaConfig implements WebMvcConfigurer {
    private static final Set<String> ROUTES = Set.of("/login", "/change-password", "/orders",
            "/customers", "/bouquets", "/analytics", "/admin/users", "/admin/audit", "/admin/swagger", "/profile");
    private static final Set<String> SERVER_PATHS = Set.of("api", "assets", "actuator", "swagger-ui",
            "v3", "webjars", "error");

    static boolean isClientNavigation(HttpServletRequest request) {
        if (request == null || !(request.getMethod().equals("GET") || request.getMethod().equals("HEAD"))) {
            return false;
        }
        String path = UrlPathHelper.defaultInstance.getPathWithinApplication(request);
        if (path.contains(".")) {
            return false;
        }
        String[] segments = path.substring(1).split("/", 2);
        if (SERVER_PATHS.contains(segments[0])) {
            return false;
        }
        String route = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
        String accept = request.getHeader(HttpHeaders.ACCEPT);
        return ROUTES.contains(route) || route.matches("/orders/[^/]+")
                || (accept != null && accept.contains("text/html"));
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**").addResourceLocations("classpath:/static/")
                .resourceChain(false).addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource resolveResourceInternal(HttpServletRequest request, String path,
                            List<? extends Resource> locations, ResourceResolverChain chain) {
                        Resource resource = super.resolveResourceInternal(request, path, locations, chain);
                        if (resource == null && isClientNavigation(request)) {
                            return super.resolveResourceInternal(request, "index.html", locations, chain);
                        }
                        return resource;
                    }
                });
    }
}
