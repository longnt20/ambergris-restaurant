package com.ambergris.ambergris.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.http.HttpMethod;
import com.ambergris.ambergris.service.AccountStateService;
import org.springframework.security.web.context.SecurityContextHolderFilter;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    SecurityFilterChain securityFilterChain(HttpSecurity http, AccountStateService accountState) throws Exception {
        return http
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/css/**", "/js/**", "/images/**", "/vendor/**", "/favicon.ico", "/login", "/register", "/error").permitAll()
                        .requestMatchers("/api/test-db").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers("/api/**").denyAll()
                        .requestMatchers("/kitchen", "/kitchen/**").hasAnyRole("ADMIN", "MANAGER", "KITCHEN")
                        .requestMatchers("/users", "/users/**").hasRole("ADMIN")
                        .requestMatchers("/employees", "/employees/**", "/reports", "/reports/**").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.GET, "/categories/new", "/categories/*/edit", "/menu-items/new", "/menu-items/*/edit", "/customers/new", "/customers/*/edit").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.GET, "/menu-images/*").authenticated()
                        .requestMatchers(HttpMethod.POST, "/categories", "/categories/**", "/menu-items", "/menu-items/**", "/customers", "/customers/**").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.GET, "/reservations/new", "/reservations/*/edit").hasAnyRole("ADMIN", "MANAGER", "WAITER")
                        .requestMatchers(HttpMethod.POST, "/reservations", "/reservations/**").hasAnyRole("ADMIN", "MANAGER", "WAITER")
                        .requestMatchers(HttpMethod.GET, "/sessions/new").hasAnyRole("ADMIN", "MANAGER", "WAITER")
                        .requestMatchers(HttpMethod.GET, "/tables/new", "/tables/*/edit").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.POST, "/tables/*/ready").hasAnyRole("ADMIN", "MANAGER", "WAITER")
                        .requestMatchers(HttpMethod.POST, "/tables", "/tables/**").hasAnyRole("ADMIN", "MANAGER")
                        .requestMatchers(HttpMethod.POST, "/sessions/*/orders/*/items/*/status").hasAnyRole("ADMIN", "MANAGER", "WAITER", "KITCHEN")
                        .requestMatchers("/sessions/*/bill", "/sessions/*/bill/new").hasAnyRole("ADMIN", "MANAGER", "CASHIER")
                        .requestMatchers(HttpMethod.POST, "/sessions", "/sessions/**", "/orders", "/orders/**").hasAnyRole("ADMIN", "MANAGER", "WAITER")
                        .requestMatchers("/bills", "/bills/**").hasAnyRole("ADMIN", "MANAGER", "CASHIER")
                        .anyRequest().authenticated())
                .formLogin(form -> form.loginPage("/login").defaultSuccessUrl("/dashboard", false).permitAll())
                .logout(Customizer.withDefaults())
                .addFilterAfter(new AccountStateFilter(accountState), SecurityContextHolderFilter.class)
                .build();
    }
}
