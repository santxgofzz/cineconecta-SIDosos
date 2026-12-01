package co.edu.icesi.cineconecta.config;

import co.edu.icesi.cineconecta.account.AccountUserDetailsService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.DefaultRedirectStrategy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;

/**
 * Configuración de seguridad para titulares de cuentas (Oracle).
 * Los administradores (MongoDB) están aislados en {@link AdminSecurityConfig} (@Order(1)).
 */
@Configuration
public class SecurityConfig {
    @Bean
    @Order(2)
    SecurityFilterChain securityFilterChain(HttpSecurity http,
                                            ObjectProvider<AccountUserDetailsService> accountUsersProvider,
                                            ObjectProvider<UserDetailsService> fallbackUsersProvider,
                                            PasswordEncoder encoder) throws Exception {
        UserDetailsService accountUsers = accountUsersProvider.getIfAvailable();
        if (accountUsers == null) {
            accountUsers = fallbackUsersProvider.orderedStream().findFirst().orElse(null);
        }
        if (accountUsers != null) {
            var provider = new DaoAuthenticationProvider(accountUsers);
            provider.setPasswordEncoder(encoder);
            http.authenticationManager(new ProviderManager(provider));
        }

        var redirect = new DefaultRedirectStrategy();
        var loginEntryPoint = new LoginUrlAuthenticationEntryPoint("/login");
        return http
                .cors(Customizer.withDefaults())
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers("/", "/css/**", "/js/**", "/images/**", "/error",
                                "/login", "/register", "/reportes/ingresos-por-plan").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/auth/csrf", "/api/catalog/preview").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/auth/register").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint((request, response, authException) -> {
                            if (wantsJson(request)) {
                                writeJsonError(response, HttpServletResponse.SC_UNAUTHORIZED,
                                        "UNAUTHENTICATED", "Debes iniciar sesión para continuar.");
                            } else {
                                loginEntryPoint.commence(request, response, authException);
                            }
                        })
                        .accessDeniedHandler((request, response, accessDeniedException) -> {
                            if (wantsJson(request)) {
                                writeJsonError(response, HttpServletResponse.SC_FORBIDDEN,
                                        "ACCESS_DENIED", "No tienes permiso o el token CSRF no es válido.");
                            } else {
                                response.sendError(HttpServletResponse.SC_FORBIDDEN);
                            }
                        }))
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .successHandler((request, response, authentication) -> {
                            if (wantsHtml(request)) {
                                redirect.sendRedirect(request, response, "/profiles");
                            } else {
                                response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                            }
                        })
                        .failureHandler((request, response, failure) -> {
                            if (wantsHtml(request)) {
                                redirect.sendRedirect(request, response, "/login?error");
                            } else {
                                writeJsonError(response, HttpServletResponse.SC_UNAUTHORIZED,
                                        "INVALID_CREDENTIALS", "Correo o contraseña incorrectos.");
                            }
                        })
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessHandler((request, response, authentication) -> {
                            if (wantsHtml(request)) {
                                redirect.sendRedirect(request, response, "/login?logout");
                            } else {
                                response.setStatus(HttpServletResponse.SC_NO_CONTENT);
                            }
                        }))
                .build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(
            @Value("${cineconecta.cors.allowed-origins:http://localhost:5173,http://127.0.0.1:5173}")
            String allowedOrigins) {
        CorsConfiguration config = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        config.setAllowedOrigins(origins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Content-Type", "Accept", "X-CSRF-TOKEN", "X-XSRF-TOKEN", "If-Match"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    private static boolean wantsHtml(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains("text/html");
    }

    private static boolean wantsJson(HttpServletRequest request) {
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains(MediaType.APPLICATION_JSON_VALUE);
    }

    private static void writeJsonError(HttpServletResponse response, int status, String code, String message)
            throws java.io.IOException {
        response.setStatus(status);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.getWriter().write("{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}");
    }
}
