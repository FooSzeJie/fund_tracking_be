package com.Jayden.personal_finance_tracking_be.security;

import com.Jayden.personal_finance_tracking_be.config.ApiKeyProperties;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.ObjectMapper;

/**
 * Enforces strict client API key classification on all {@code /api/**} routes.
 * <ul>
 *   <li>{@code /api/v1/**} (except {@code /api/v1/admin/**}) requires {@code API_KEY_MOBILE}</li>
 *   <li>{@code /api/v1/admin/**} requires {@code API_KEY_DASHBOARD}</li>
 * </ul>
 * Missing/unknown keys return {@code 401 Unauthorized}; mixing a Mobile key on Dashboard
 * endpoints (or vice versa) returns {@code 403 Forbidden}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    public static final String REQUEST_ATTR_CLIENT_APP = "pft.clientApp";

    private final ApiKeyProperties apiKeyProperties;
    private final ObjectMapper objectMapper;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        ClientApp requiredClient = ClientApp.requiredForPath(request.getRequestURI());
        if (requiredClient == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String headerName = apiKeyProperties.headerName();
        String rawKey = request.getHeader(headerName);
        if (rawKey == null || rawKey.isBlank()) {
            writeProblem(
                    request,
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "Unauthorized",
                    "Missing required API key header (" + headerName + ")"
            );
            return;
        }

        String providedKey = rawKey.trim();
        ClientApp resolvedClient = resolveClient(providedKey);
        if (resolvedClient == null) {
            log.debug("Rejected unknown API key on {}", request.getRequestURI());
            writeProblem(
                    request,
                    response,
                    HttpStatus.UNAUTHORIZED,
                    "Unauthorized",
                    "Invalid API key"
            );
            return;
        }

        if (resolvedClient != requiredClient) {
            log.warn(
                    "Blocked cross-client API key usage: {} key attempted to access {} endpoint {}",
                    resolvedClient,
                    requiredClient,
                    request.getRequestURI()
            );
            writeProblem(
                    request,
                    response,
                    HttpStatus.FORBIDDEN,
                    "Forbidden",
                    "API key for " + resolvedClient + " is not permitted to access " + requiredClient + " endpoints"
            );
            return;
        }

        request.setAttribute(REQUEST_ATTR_CLIENT_APP, resolvedClient);
        filterChain.doFilter(request, response);
    }

    private ClientApp resolveClient(String providedKey) {
        if (constantTimeEquals(providedKey, apiKeyProperties.mobileKey())) {
            return ClientApp.MOBILE;
        }
        if (constantTimeEquals(providedKey, apiKeyProperties.dashboardKey())) {
            return ClientApp.DASHBOARD;
        }
        return null;
    }

    private boolean constantTimeEquals(String a, String b) {
        if (a == null || b == null || a.isEmpty() || b.isEmpty()) {
            return false;
        }
        return MessageDigest.isEqual(
                a.getBytes(StandardCharsets.UTF_8),
                b.getBytes(StandardCharsets.UTF_8)
        );
    }

    private void writeProblem(
            HttpServletRequest request,
            HttpServletResponse response,
            HttpStatus status,
            String title,
            String detail
    ) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(title);
        problem.setInstance(URI.create(request.getRequestURI()));

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        objectMapper.writeValue(response.getOutputStream(), problem);
    }
}
