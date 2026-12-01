package ru.mirea.flowershop.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.WebUtils;
import ru.mirea.flowershop.service.AuthService;

import java.io.IOException;
import java.util.Locale;

public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final AccessTokens tokens;
    private final AuthService auth;
    private final RequestMatcher swagger;

    public JwtAuthenticationFilter(AccessTokens tokens, AuthService auth, RequestMatcher swagger) {
        this.tokens = tokens;
        this.auth = auth;
        this.swagger = swagger;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = tokenFrom(request);
        if (token != null) {
            var identity = parse(token);
            if (identity != null) {
                auth.authenticate(identity).ifPresent(user -> {
                    var authorities = user.roles().stream()
                            .map(role -> new SimpleGrantedAuthority("ROLE_" + role.name())).toList();
                    var context = SecurityContextHolder.createEmptyContext();
                    context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(
                            new AuthPrincipal(identity, user), null, authorities));
                    SecurityContextHolder.setContext(context);
                });
            }
        }
        chain.doFilter(request, response);
    }

    private AccessTokens.Identity parse(String token) {
        try {
            return tokens.read(token);
        } catch (JwtException | IllegalArgumentException ex) {
            return null;
        }
    }

    private String tokenFrom(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization != null) {
            return authorization.toLowerCase(Locale.ROOT).startsWith("bearer ")
                    ? authorization.substring(7) : null;
        }
        if (swagger.matches(request)) {
            var cookie = WebUtils.getCookie(request, AuthCookies.SWAGGER);
            return cookie == null ? null : cookie.getValue();
        }
        return null;
    }
}
