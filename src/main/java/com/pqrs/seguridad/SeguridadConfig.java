package com.pqrs.seguridad;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

@Configuration
@EnableWebSecurity
public class SeguridadConfig {

    @Bean
    public PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(); }

    @Bean
    public SecurityContextRepository securityContextRepository() { return new HttpSessionSecurityContextRepository(); }

    @Bean
    public AuthenticationManager authenticationManager(UsuarioDetallesServicio detalles, PasswordEncoder encoder) {
        DaoAuthenticationProvider proveedor = new DaoAuthenticationProvider(detalles);
        proveedor.setPasswordEncoder(encoder);
        return new ProviderManager(proveedor);
    }

    @Bean
    public SecurityFilterChain filtros(HttpSecurity http, SecurityContextRepository contextRepo) throws Exception {
        http
            // CSRF desactivado de forma consciente: la API solo acepta JSON/multipart y la cookie de sesión
            // es HttpOnly + SameSite=Lax, por lo que el navegador no la envía en POST entre sitios.
            // Si se sirve el frontend desde OTRO dominio, hay que reactivar CSRF (CookieCsrfTokenRepository).
            .csrf(csrf -> csrf.disable())
            .securityContext(sc -> sc.securityContextRepository(contextRepo))
            .formLogin(f -> f.disable())
            .httpBasic(b -> b.disable())
            .logout(l -> l.disable())
            .exceptionHandling(e -> e
                .authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED))
                .accessDeniedHandler((req, res, ex) -> res.setStatus(HttpStatus.FORBIDDEN.value())))
            .authorizeHttpRequests(a -> a
                // Público: el ciudadano NO inicia sesión (acta RF-01, RF-14)
                .requestMatchers("/api/publico/**", "/api/auth/login").permitAll()
                // Cada rol, solo lo suyo
                .requestMatchers("/api/analista/**").hasRole("ANALISTA")
                .requestMatchers("/api/responsable/**").hasRole("RESPONSABLE")
                .requestMatchers("/api/seguimiento/**").hasAnyRole("ANALISTA", "SUPERVISOR", "ADMIN")
                .requestMatchers("/api/supervisor/**").hasAnyRole("SUPERVISOR", "ADMIN")
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                // Cualquier otra ruta de la API exige sesión (p. ej. /api/adjuntos, /api/auth/me)
                .requestMatchers("/api/**").authenticated()
                // Archivos estáticos del frontend: públicos (los datos siempre están detrás de la API)
                .anyRequest().permitAll());
        return http.build();
    }
}
