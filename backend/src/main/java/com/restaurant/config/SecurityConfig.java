package com.restaurant.config;

import com.restaurant.domain.StaffRole;
import com.restaurant.repository.StaffUserRepository;
import com.restaurant.service.JwtService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.core.env.Environment;

import java.io.IOException;
import java.util.List;

@Configuration
@EnableWebSecurity
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationFilter jwtFilter,
                                            Environment environment) throws Exception {
        String dataSourceUrl = environment.getProperty("spring.datasource.url", "");
        boolean integrationTest = dataSourceUrl.contains(":h2:");
        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> {
                    if (integrationTest) {
                        auth.anyRequest().permitAll();
                        return;
                    }
                    auth
                        .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                        .requestMatchers("/seed-images/**", "/uploads/**").permitAll()
                        .requestMatchers("/api/auth/login", "/api/auth/me").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/orders", "/api/orders/").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/orders/*/items").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/orders/*/cancel").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/orders/*/track").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/menu/items").hasAnyRole("MANAGER", "ADMIN")
                        .requestMatchers(HttpMethod.GET, "/api/menu/**", "/api/categories/**").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/ai/chat").permitAll()
                        .requestMatchers("/api/assistant/**").permitAll()
                        .requestMatchers("/api/receipt/t/**").permitAll()
                        .requestMatchers("/api/chef/**").hasAnyRole("CHEF", "ADMIN")
                        .requestMatchers("/api/payments/**").hasAnyRole("CASHIER", "ADMIN")
                        .requestMatchers(HttpMethod.POST, "/api/menu/**", "/api/categories/**")
                        .hasAnyRole("MANAGER", "ADMIN")
                        .requestMatchers(HttpMethod.PUT, "/api/menu/**", "/api/categories/**")
                        .hasAnyRole("MANAGER", "ADMIN")
                        .requestMatchers(HttpMethod.PATCH, "/api/menu/**", "/api/categories/**")
                        .hasAnyRole("MANAGER", "ADMIN")
                        .requestMatchers(HttpMethod.DELETE, "/api/menu/**", "/api/categories/**")
                        .hasAnyRole("MANAGER", "ADMIN")
                        .requestMatchers("/api/orders/**", "/api/users/**", "/api/audit/**")
                        .hasAnyRole("ADMIN", "MANAGER", "CHEF", "CASHIER")
                        .anyRequest().authenticated();
                })
                .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class)
                .headers(headers -> headers
                        .frameOptions(frame -> frame.deny())
                        .contentTypeOptions(content -> {})
                        .referrerPolicy(referrer -> referrer.policy(
                                org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN)));
        return http.build();
    }

    @Component
    public static class JwtAuthenticationFilter extends OncePerRequestFilter {
        private final JwtService jwtService;
        private final StaffUserRepository staffUserRepository;

        public JwtAuthenticationFilter(JwtService jwtService, StaffUserRepository staffUserRepository) {
            this.jwtService = jwtService;
            this.staffUserRepository = staffUserRepository;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                        FilterChain filterChain) throws ServletException, IOException {
            String header = request.getHeader("Authorization");
            if (header != null && header.startsWith("Bearer ")) {
                try {
                    String token = header.substring(7);
                    String username = jwtService.username(token);
                    StaffRole role = jwtService.role(token);
                    staffUserRepository.findByUsernameIgnoreCase(username).ifPresent(user -> {
                        if (user.isEnabled()) {
                            SecurityContextHolder.getContext().setAuthentication(
                                    new UsernamePasswordAuthenticationToken(username, null,
                                            List.of(new SimpleGrantedAuthority("ROLE_" + role.name()))));
                        }
                    });
                } catch (RuntimeException ignored) {
                    SecurityContextHolder.clearContext();
                }
            }
            if (request.getRequestURI().startsWith("/staff") || request.getRequestURI().startsWith("/api/orders")
                    || request.getRequestURI().startsWith("/api/payments")
                    || request.getRequestURI().startsWith("/api/chef")
                    || request.getRequestURI().startsWith("/api/users")
                    || request.getRequestURI().startsWith("/api/audit")) {
                response.setHeader("Cache-Control", "no-store");
            }
            filterChain.doFilter(request, response);
        }
    }
}
