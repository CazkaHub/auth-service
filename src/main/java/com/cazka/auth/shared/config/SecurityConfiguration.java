package com.cazka.auth.shared.config;

import com.cazka.auth.authentication.application.port.AccessTokenProvider;
import com.cazka.auth.shared.api.ApiErrorResponse;
import com.cazka.auth.shared.observability.AuthServiceMetrics;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import tools.jackson.databind.ObjectMapper;

@Configuration
@EnableWebSecurity
public class SecurityConfiguration {

    @Autowired private AccessTokenProvider accessTokenProvider;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private AuthServiceMetrics metrics;
    @Autowired private Clock clock;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) {
        JwtAuthenticationFilter jwtFilter =
                new JwtAuthenticationFilter(accessTokenProvider, objectMapper, metrics, clock);

        return http.csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(
                        session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(auth ->
                        auth.requestMatchers(HttpMethod.POST, "/api/v1/auth/login")
                                .permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/v1/auth/refresh")
                                .permitAll()
                                .requestMatchers("/actuator/health/**", "/actuator/info")
                                .permitAll()
                                .requestMatchers(HttpMethod.POST, "/api/v1/auth/logout")
                                .hasAnyRole("OWNER", "OPERATOR")
                                .requestMatchers(HttpMethod.GET, "/api/v1/auth/me")
                                .hasAnyRole("OWNER", "OPERATOR")
                                .requestMatchers(
                                        HttpMethod.PATCH,
                                        "/api/v1/auth/me",
                                        "/api/v1/auth/me/password")
                                .hasAnyRole("OWNER", "OPERATOR")
                                .requestMatchers("/api/v1/auth/users", "/api/v1/auth/users/**")
                                .hasRole("OWNER")
                                .anyRequest()
                                .authenticated())
                .exceptionHandling(ex ->
                        ex.authenticationEntryPoint(
                                        (_, response, _) -> {
                                            response.setStatus(HttpStatus.UNAUTHORIZED.value());
                                            response.setContentType(
                                                    MediaType.APPLICATION_JSON_VALUE);
                                            response.setCharacterEncoding(
                                                    StandardCharsets.UTF_8.name());
                                            ApiErrorResponse body =
                                                    ApiErrorResponse.of(
                                                            "ERR_UNAUTHORIZED",
                                                            "Token autentikasi tidak valid atau tidak ditemukan",
                                                            clock.instant());
                                            response.getWriter()
                                                    .write(objectMapper.writeValueAsString(body));
                                        })
                                .accessDeniedHandler((_, response, _) -> {
                                    response.setStatus(HttpStatus.FORBIDDEN.value());
                                    response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                                    response.setCharacterEncoding(StandardCharsets.UTF_8.name());
                                    ApiErrorResponse body =
                                            ApiErrorResponse.of(
                                                    "ERR_FORBIDDEN",
                                                    "Anda tidak memiliki izin untuk mengakses resource ini",
                                                    clock.instant());
                                    response.getWriter()
                                            .write(objectMapper.writeValueAsString(body));
                                }))
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }
}
