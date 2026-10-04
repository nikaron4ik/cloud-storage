package gsu.cloudstorage.server.auth;

import gsu.cloudstorage.api.dto.ErrorCode;
import gsu.cloudstorage.server.common.UnauthorizedException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Component
public class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final HandlerExceptionResolver resolver;

    public ProblemAuthenticationEntryPoint(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public void commence(HttpServletRequest request,
                         HttpServletResponse response,
                         AuthenticationException authException) {
        ErrorCode code = request.getAttribute(JwtAuthFilter.AUTH_ERROR_ATTRIBUTE) instanceof ErrorCode reason
                ? reason
                : ErrorCode.AUTH_TOKEN_INVALID;

        resolver.resolveException(request, response, null, new UnauthorizedException(code));
    }
}
