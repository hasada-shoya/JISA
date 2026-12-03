package com.nttdata.eats.deliveryapp.common.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.List;

/**
 * JWT 認証フィルター。
 * API Gateway が署名検証済みのため、ペイロードをデコードしてユーザー情報を取得するのみ。
 * principal は Cognito の標準 sub、cognito:groups[0] はロールとして使用する。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String BEARER_PREFIX = "Bearer ";
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain) throws ServletException, IOException {

        String token = resolveToken(request);
        if (token != null) {
            try {
                String[] parts = token.split("\\.");
                if (parts.length >= 2) {
                    byte[] decoded = Base64.getUrlDecoder().decode(padBase64(parts[1]));
                    JsonNode claims = objectMapper.readTree(new String(decoded, StandardCharsets.UTF_8));
                    String sub = claims.path("sub").asText(null);
                    if (sub != null && !sub.isBlank()) {
                        String role = extractRoleFromGroups(claims);
                        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                                sub, token,
                                List.of(new SimpleGrantedAuthority("ROLE_" + role.toUpperCase())));
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    }
                }
            } catch (Exception ignored) {
                // JWT パース失敗時は未認証のまま継続
            }
        }
        filterChain.doFilter(request, response);
    }

    private String resolveToken(HttpServletRequest request) {
        String authorization = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authorization != null && authorization.startsWith(BEARER_PREFIX)) {
            return authorization.substring(BEARER_PREFIX.length()).trim();
        }
        return null;
    }

    private String padBase64(String base64) {
        int padding = 4 - base64.length() % 4;
        return padding < 4 ? base64 + "=".repeat(padding) : base64;
    }

    private String extractRoleFromGroups(JsonNode claims) {
        JsonNode groups = claims.path("cognito:groups");
        if (groups.isArray() && groups.size() > 0) {
            return groups.get(0).asText("consumer");
        }
        return "consumer";
    }
}
