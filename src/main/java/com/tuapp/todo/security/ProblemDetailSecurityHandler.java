package com.tuapp.todo.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.oauth2.server.resource.web.access.BearerTokenAccessDeniedHandler;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;


/**
 * Errors produced by the security filter chain never
 * reach @ControllerAdvice, so they need their own writer.
 * 401 -> AuthenticationEntryPoint, 403 -> AccessDeniedHandler.
 * Both answer with a ProblemDetail (RFC 9457), like the rest of the API
 */
@Component
public class ProblemDetailSecurityHandler implements AuthenticationEntryPoint, AccessDeniedHandler {

    /**
     * Spring's own Bearer implementations set the status and the
     * WWW-Authenticate header (RFC 6750 section 3)
     * We delegate to them and only add the body, so that header is not lost
     */
    private final AuthenticationEntryPoint bearerEntryPoint =
            new BearerTokenAuthenticationEntryPoint();
    private final AccessDeniedHandler bearerAccessDeniedHandler =
            new BearerTokenAccessDeniedHandler();

    /**
     * Spring Boot 4's serializer (before it was com.fasterxml).
     * Spring exposes it as a bean and injects in constructor
     * **/
    private final JsonMapper jsonMapper;

    public ProblemDetailSecurityHandler(JsonMapper jsonMapper) {
        this.jsonMapper = jsonMapper;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
                         AuthenticationException authException) throws IOException, ServletException {
        bearerEntryPoint.commence(request, response, authException);
        // Generic because Expired, Bad signature, etc, must not be echoed back in the body
        writeBody(request, response, HttpStatus.UNAUTHORIZED,
                "Authentication is required to access this resource");
    }

    @Override
    public void handle(HttpServletRequest request, HttpServletResponse response,
                       AccessDeniedException accessDeniedException) throws IOException, ServletException {
        bearerAccessDeniedHandler.handle(request, response, accessDeniedException);
        // Generic because details must not be echoed back in the body
        writeBody(request, response, HttpStatus.FORBIDDEN,
                "You do not have permission to access this resource");
    }

    private void writeBody(HttpServletRequest request, HttpServletResponse response,
                           HttpStatus status, String detail) throws IOException {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setInstance(URI.create(request.getRequestURI()));

        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        jsonMapper.writeValue(response.getOutputStream(), problem);
    }


}