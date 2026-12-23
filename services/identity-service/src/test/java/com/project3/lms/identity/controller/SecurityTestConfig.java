package com.project3.lms.identity.controller;

import com.project3.lms.identity.security.CustomUserDetailsService;
import com.project3.lms.identity.security.JwtService;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;

@TestConfiguration
@EnableMethodSecurity
public class SecurityTestConfig {

    @Bean
    SecurityFilterChain testChain(HttpSecurity http) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(a -> a.anyRequest().permitAll());
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    JwtService jwtService() {
        return org.mockito.Mockito.mock(JwtService.class);
    }

    @Bean
    CustomUserDetailsService customUserDetailsService() {
        return org.mockito.Mockito.mock(CustomUserDetailsService.class);
    }
}