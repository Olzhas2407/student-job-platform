package kz.studentjobs.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.DispatcherType;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import org.springframework.http.HttpMethod;

import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;

import org.springframework.security.config.http.SessionCreationPolicy;

import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    public JwtAuthenticationEntryPoint
    jwtAuthenticationEntryPoint(
            ObjectMapper objectMapper
    ) {
        return new JwtAuthenticationEntryPoint(
                objectMapper
        );
    }

    @Bean
    public JwtAccessDeniedHandler
    jwtAccessDeniedHandler(
            ObjectMapper objectMapper
    ) {
        return new JwtAccessDeniedHandler(
                objectMapper
        );
    }

    @Bean
    public JwtAuthenticationConverter
    jwtAuthenticationConverter() {

        JwtGrantedAuthoritiesConverter rolesConverter =
                new JwtGrantedAuthoritiesConverter();

        rolesConverter.setAuthoritiesClaimName(
                "roles"
        );

        rolesConverter.setAuthorityPrefix(
                "ROLE_"
        );

        JwtAuthenticationConverter converter =
                new JwtAuthenticationConverter();

        converter.setJwtGrantedAuthoritiesConverter(
                rolesConverter
        );

        return converter;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            JwtAuthenticationConverter jwtAuthenticationConverter,
            JwtAuthenticationEntryPoint authenticationEntryPoint,
            JwtAccessDeniedHandler accessDeniedHandler
    ) throws Exception {

        http
                .csrf(AbstractHttpConfigurer::disable)

                .formLogin(
                        AbstractHttpConfigurer::disable
                )

                .httpBasic(
                        AbstractHttpConfigurer::disable
                )

                .sessionManagement(session ->
                        session.sessionCreationPolicy(
                                SessionCreationPolicy.STATELESS
                        )
                )

                .exceptionHandling(exceptions ->
                        exceptions
                                .authenticationEntryPoint(
                                        authenticationEntryPoint
                                )
                                .accessDeniedHandler(
                                        accessDeniedHandler
                                )
                )

                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/auth/login",
                                "/api/v1/auth/register"
                        )
                        .permitAll()

                        .requestMatchers(
                                HttpMethod.GET,
                                "/actuator/**"
                        )
                        // Only health/info are exposed. Unmapped actuator paths return 404,
                        // not an authentication error.
                        .permitAll()

                        .requestMatchers(
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs/**"
                        )
                        .permitAll()

                        .requestMatchers(
                                "/",
                                "/index.html",
                                "/styles.css",
                                "/app.js"
                        )
                        .permitAll()

                        .requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/applications/*/submit"
                        )
                        .hasRole("MANAGER")

                        .requestMatchers(HttpMethod.GET, "/api/v1/applications/mine")
                        .hasRole("STUDENT")

                        .requestMatchers(HttpMethod.POST, "/api/v1/applications")
                        .hasAnyRole("STUDENT", "RECRUITER", "MANAGER")

                        .requestMatchers(HttpMethod.GET, "/api/v1/applications/*")
                        .hasAnyRole("STUDENT", "RECRUITER", "MANAGER")

                        // Portal permissions are enforced before the legacy API catch-all.
                        .requestMatchers(HttpMethod.GET, "/api/v1/portal/vacancies")
                        .hasAnyRole("STUDENT", "RECRUITER", "MANAGER")
                        .requestMatchers(HttpMethod.GET, "/api/v1/portal/my-vacancies")
                        .hasRole("RECRUITER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/portal/vacancies", "/api/v1/portal/vacancies/*/close")
                        .hasRole("RECRUITER")
                        .requestMatchers(HttpMethod.POST, "/api/v1/portal/vacancies/*/apply")
                        .hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/v1/portal/my-applications")
                        .hasRole("STUDENT")
                        .requestMatchers(HttpMethod.GET, "/api/v1/portal/applications")
                        .hasRole("MANAGER")
                        .requestMatchers("/api/v1/portal/**")
                        .denyAll()

                        .requestMatchers(
                                "/api/v1/**"
                        )
                        .hasAnyRole(
                                "RECRUITER",
                                "MANAGER"
                        )

                        .requestMatchers(
                                "/api/me"
                        )
                        .hasAnyRole(
                                "STUDENT",
                                "RECRUITER",
                                "MANAGER"
                        )

                        .anyRequest()
                        .denyAll()
                )

                .oauth2ResourceServer(oauth ->
                        oauth
                                .jwt(jwt ->
                                        jwt.jwtAuthenticationConverter(
                                                jwtAuthenticationConverter
                                        )
                                )
                                .authenticationEntryPoint(
                                        authenticationEntryPoint
                                )
                                .accessDeniedHandler(
                                        accessDeniedHandler
                                )
                );

        return http.build();
    }
}