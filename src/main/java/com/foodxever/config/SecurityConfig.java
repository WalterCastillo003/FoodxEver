package com.foodxever.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

@Configuration
public class SecurityConfig {
    private final FoodxEverLoginSuccessHandler loginSuccessHandler;

    public SecurityConfig(FoodxEverLoginSuccessHandler loginSuccessHandler) {
        this.loginSuccessHandler = loginSuccessHandler;
    }

    /** API REST: se consume desde Postman u otros clientes mediante HTTP Basic. */
    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http) throws Exception {
        http.securityMatcher("/api/**")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET,
                                "/api/productos", "/api/productos/**",
                                "/api/establecimientos", "/api/establecimientos/**",
                                "/api/tipo-cambio").permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/reservas").hasRole("CONSUMIDOR")
                        .requestMatchers(HttpMethod.GET, "/api/reservas/mias", "/api/reservas/*").hasAnyRole("CONSUMIDOR", "ADMIN")
                        .requestMatchers("/api/**").hasRole("ADMIN"))
                .httpBasic(Customizer.withDefaults())
                .exceptionHandling(ex -> ex.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)));
        return http.build();
    }

    /** Aplicación Thymeleaf: sesión, login por correo y formularios protegidos con CSRF. */
    @Bean
    @Order(2)
    public SecurityFilterChain webSecurityFilterChain(HttpSecurity http) throws Exception {
        http.authorizeHttpRequests(auth -> auth
                .requestMatchers("/", "/login", "/registro", "/activar-cuenta", "/css/**", "/js/**", "/img/**", "/favicon.ico").permitAll()
                .requestMatchers(HttpMethod.POST, "/registro").permitAll()
                .requestMatchers(HttpMethod.GET,
                        "/productos", "/productos/buscar", "/productos/detalle/**",
                        "/establecimientos", "/establecimientos/buscar", "/establecimientos/detalle/**",
                        "/resenas", "/tipo-cambio").permitAll()
                .requestMatchers("/administracion", "/administracion/**", "/estadisticas", "/estadisticas/**",
                        "/consultas", "/consultas/**", "/pagos", "/pagos/**").hasRole("ADMIN")
                .requestMatchers("/establecimientos/mi-panel").hasRole("ESTABLECIMIENTO")
                .requestMatchers("/establecimientos/nuevo", "/establecimientos/guardar", "/establecimientos/eliminar/**", "/establecimientos/*/cuenta").hasRole("ADMIN")
                .requestMatchers("/establecimientos/editar/**", "/establecimientos/actualizar/**").hasAnyRole("ADMIN", "ESTABLECIMIENTO")
                .requestMatchers("/productos/nuevo", "/productos/guardar", "/productos/editar/**", "/productos/actualizar/**", "/productos/eliminar/**").hasAnyRole("ADMIN", "ESTABLECIMIENTO")
                .requestMatchers("/reservas/nueva", "/reservas/guardar").hasRole("CONSUMIDOR")
                .requestMatchers("/reservas/editar/**", "/reservas/actualizar/**", "/reservas/eliminar/**").hasRole("ADMIN")
                .requestMatchers("/reservas/completar/**").hasAnyRole("ADMIN", "ESTABLECIMIENTO")
                .requestMatchers("/resenas/nuevo", "/resenas/nueva", "/resenas/guardar").hasRole("CONSUMIDOR")
                .requestMatchers("/resenas/editar/**", "/resenas/actualizar/**", "/resenas/eliminar/**").hasRole("ADMIN")
                .requestMatchers("/reservas", "/reservas/**", "/resenas/**", "/perfil").authenticated()
                .anyRequest().authenticated())
                .formLogin(form -> form
                        .loginPage("/login")
                        .loginProcessingUrl("/login")
                        .usernameParameter("correo")
                        .passwordParameter("contrasena")
                        .successHandler(loginSuccessHandler)
                        .failureUrl("/login?error=true")
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/logout")
                        .logoutSuccessUrl("/?logout")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID")
                        .permitAll());
        return http.build();
    }
}
