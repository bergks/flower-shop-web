package ru.mirea.flowershop.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.security.SecurityScheme;
import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.access.expression.method.DefaultMethodSecurityExpressionHandler;
import org.springframework.security.access.expression.method.MethodSecurityExpressionHandler;
import org.springframework.security.access.hierarchicalroles.RoleHierarchy;
import org.springframework.security.access.hierarchicalroles.RoleHierarchyImpl;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import ru.mirea.flowershop.domain.RoleName;
import ru.mirea.flowershop.error.ApiError;
import ru.mirea.flowershop.security.AccessTokens;
import ru.mirea.flowershop.security.AuthPrincipal;
import ru.mirea.flowershop.security.JwtAuthenticationFilter;
import ru.mirea.flowershop.service.AuthService;

import java.time.Clock;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    Clock clock() {
        return Clock.systemUTC();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    static RoleHierarchy roleHierarchy() {
        return RoleHierarchyImpl.fromHierarchy("ROLE_ADMIN > ROLE_MANAGER\nROLE_MANAGER > ROLE_VIEWER");
    }

    @Bean
    static MethodSecurityExpressionHandler methodSecurityExpressionHandler(RoleHierarchy hierarchy) {
        var handler = new DefaultMethodSecurityExpressionHandler();
        handler.setRoleHierarchy(hierarchy);
        return handler;
    }

    @Bean
    OpenAPI openApi() {
        return new OpenAPI().components(new Components().addSecuritySchemes("bearerAuth",
                new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT")));
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, AccessTokens tokens, AuthService auth, ObjectMapper json,
                                 @Value("${app.cookie-secure}") boolean secure) throws Exception {
        var paths = PathPatternRequestMatcher.withDefaults();
        var swagger = new OrRequestMatcher(paths.matcher("/swagger-ui.html"),
                paths.matcher("/swagger-ui/**"), paths.matcher("/v3/api-docs/**"));
        var swaggerEntry = new OrRequestMatcher(paths.matcher(HttpMethod.GET, "/swagger-ui.html"),
                paths.matcher(HttpMethod.GET, "/swagger-ui/index.html"));
        var csrfPaths = new OrRequestMatcher(paths.matcher(HttpMethod.POST, "/api/auth/login"),
                paths.matcher(HttpMethod.POST, "/api/auth/refresh"),
                paths.matcher(HttpMethod.POST, "/api/auth/logout"));
        var csrfTokens = new CookieCsrfTokenRepository();
        csrfTokens.setCookieCustomizer(cookie -> cookie.path("/api/auth").secure(secure)
                .httpOnly(true).sameSite("Strict"));

        return http.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .csrf(csrf -> csrf.csrfTokenRepository(csrfTokens).requireCsrfProtectionMatcher(csrfPaths))
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, failure) -> {
                            String accept = request.getHeader(HttpHeaders.ACCEPT);
                            if (swaggerEntry.matches(request) && request.getHeader(HttpHeaders.AUTHORIZATION) == null
                                    && accept != null && accept.contains(MediaType.TEXT_HTML_VALUE)) {
                                response.sendRedirect(request.getContextPath() + "/login?swagger=1");
                                return;
                            }
                            response.setStatus(401);
                            response.setHeader(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            json.writeValue(response.getOutputStream(),
                                    ApiError.of(request, "UNAUTHORIZED", "Valid access token required"));
                        })
                        .accessDeniedHandler((request, response, failure) -> {
                            response.setStatus(403);
                            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                            ApiError error;
                            if (failure instanceof CsrfException) {
                                error = ApiError.of(request, "CSRF_REJECTED", "Missing or invalid CSRF token");
                            } else if (request.getUserPrincipal() instanceof org.springframework.security.core.Authentication a
                                    && a.getPrincipal() instanceof AuthPrincipal principal
                                    && principal.user().mustChangePassword()) {
                                error = ApiError.of(request, "PASSWORD_CHANGE_REQUIRED", "Change the temporary password first");
                            } else {
                                error = ApiError.of(request, "FORBIDDEN", "Access denied");
                            }
                            json.writeValue(response.getOutputStream(), error);
                        }))
                .authorizeHttpRequests(requests -> requests
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/api/auth/csrf").permitAll()
                        .requestMatchers(csrfPaths).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/native/login",
                                "/api/auth/native/refresh", "/api/auth/native/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/me").authenticated()
                        .requestMatchers(HttpMethod.POST, "/api/auth/change-password").authenticated()
                        .requestMatchers(swagger).access((authentication, context) -> {
                            Object principal = authentication.get().getPrincipal();
                            return new AuthorizationDecision(principal instanceof AuthPrincipal current
                                    && !current.user().mustChangePassword()
                                    && current.user().roles().contains(RoleName.ADMIN));
                        })
                        .requestMatchers(paths.matcher("/api/admin/**")).access((authentication, context) -> {
                            Object principal = authentication.get().getPrincipal();
                            return new AuthorizationDecision(principal instanceof AuthPrincipal current
                                    && !current.user().mustChangePassword()
                                    && current.user().roles().contains(RoleName.ADMIN));
                        })
                        .requestMatchers("/api/**").access((authentication, context) ->
                                new AuthorizationDecision(authentication.get().getPrincipal() instanceof AuthPrincipal current
                                        && !current.user().mustChangePassword() && !current.user().roles().isEmpty()))
                        .requestMatchers(SpaConfig::isClientNavigation).permitAll()
                        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/assets/**").permitAll()
                        .requestMatchers(HttpMethod.HEAD, "/", "/index.html", "/assets/**").permitAll()
                        .anyRequest().denyAll())
                .addFilterBefore(new JwtAuthenticationFilter(tokens, auth, swagger),
                        UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
