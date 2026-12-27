package com.codereview.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@Profile("bootstrap")
class BootstrapSecurity {
    @Bean
    SecurityFilterChain bootstrapChain(HttpSecurity http) throws Exception {
        return http.authorizeHttpRequests(requests -> requests
                .requestMatchers("/api/health").permitAll()
                .anyRequest().denyAll()).build();
    }
}
