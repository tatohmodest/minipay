package com.minipay.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.web.SecurityFilterChain;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

@Configuration
@EnableConfigurationProperties(SessionProperties.class)
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, BearerTokenResolver cookieTokenResolver,
                                            ObjectMapper json) throws Exception {
        http
                // No server-side session: every request carries its own signed token.
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // CSRF tokens are not needed: the session cookie is SameSite=Strict (see SessionCookies).
                .csrf(csrf -> csrf.disable())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/api/auth/**", "/api/fees").permitAll()
                        // PayUnit's callback: no session. It only triggers a status check (see MomoController).
                        .requestMatchers(org.springframework.http.HttpMethod.POST, "/api/payunit/notify").permitAll()
                        // Kubernetes probes call these without a session.
                        .requestMatchers("/actuator/health", "/actuator/health/**").permitAll()
                        .requestMatchers("/swagger-ui.html", "/swagger-ui/**", "/v3/api-docs/**").permitAll()
                        // Admin API: the token must carry scope "admin" (and AdminService re-checks the DB).
                        .requestMatchers("/api/admin/**").hasAuthority("SCOPE_admin")
                        .anyRequest().authenticated())
                // Validate the JWT from the cookie on every request; on success the user id is available
                // to controllers via @AuthenticationPrincipal Jwt.
                .oauth2ResourceServer(o -> o
                        .bearerTokenResolver(cookieTokenResolver)
                        .jwt(jwt -> {})
                        .authenticationEntryPoint((req, res, e) -> problem(res, json, HttpStatus.UNAUTHORIZED,
                                "Unauthorized", "Please sign in.")))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) -> problem(res, json,
                                HttpStatus.UNAUTHORIZED, "Unauthorized", "Please sign in."))
                        .accessDeniedHandler((req, res, ex) -> problem(res, json,
                                HttpStatus.FORBIDDEN, "Forbidden", "You don't have access to this.")));
        return http.build();
    }

    /** Reads the token from the mp_session cookie instead of the usual "Authorization: Bearer" header. */
    @Bean
    BearerTokenResolver cookieTokenResolver() {
        return (HttpServletRequest request) -> {
            // Never validate a (possibly expired) cookie on the auth endpoints themselves,
            // otherwise a stale cookie would block the user from logging in again.
            String uri = request.getRequestURI();
            if (uri.startsWith("/api/auth/") || uri.equals("/api/fees") || uri.startsWith("/actuator/")
                    || uri.equals("/api/payunit/notify")) {
                return null;
            }
            Cookie[] cookies = request.getCookies();
            if (cookies == null) {
                return null;
            }
            for (Cookie cookie : cookies) {
                if (SessionCookies.NAME.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
                    return cookie.getValue();
                }
            }
            return null;
        };
    }

    @Bean
    SecretKey sessionKey(SessionProperties props) {
        return new SecretKeySpec(props.secret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    JwtEncoder jwtEncoder(SecretKey sessionKey) {
        return new NimbusJwtEncoder(new ImmutableSecret<>(sessionKey));
    }

    @Bean
    JwtDecoder jwtDecoder(SecretKey sessionKey) {
        return NimbusJwtDecoder.withSecretKey(sessionKey).macAlgorithm(MacAlgorithm.HS256).build();
    }

    /** BCrypt: slow on purpose and salted, so a leaked database cannot be reversed into passwords/PINs. */
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static void problem(HttpServletResponse res, ObjectMapper json, HttpStatus status,
                                String title, String detail) throws IOException {
        ProblemDetail body = ProblemDetail.forStatusAndDetail(status, detail);
        body.setTitle(title);
        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        json.writeValue(res.getOutputStream(), body);
    }
}
