package ru.mirea.flowershop.error;

import jakarta.servlet.http.HttpServletRequest;
import ru.mirea.flowershop.filter.CorrelationIdFilter;

import java.util.Map;

public record ApiError(String code, String message, Map<String, String> fieldErrors, String correlationId) {
    public static ApiError of(HttpServletRequest request, String code, String message) {
        return new ApiError(code, message, Map.of(), correlationId(request));
    }

    static String correlationId(HttpServletRequest request) {
        return (String) request.getAttribute(CorrelationIdFilter.KEY);
    }
}
