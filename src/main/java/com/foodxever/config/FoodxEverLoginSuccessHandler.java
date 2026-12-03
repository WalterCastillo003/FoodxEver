package com.foodxever.config;

import com.foodxever.model.Usuario;
import com.foodxever.repository.UsuarioRepository;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;

/** Mantiene temporalmente usuarioActual para las vistas/controladores originales. */
@Component
public class FoodxEverLoginSuccessHandler implements AuthenticationSuccessHandler {
    private final UsuarioRepository usuarioRepository;

    public FoodxEverLoginSuccessHandler(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws IOException, ServletException {
        Usuario usuario = usuarioRepository.findByCorreoIgnoreCase(authentication.getName())
                .orElseThrow(() -> new ServletException("No se encontró el usuario autenticado."));
        request.getSession(true).setAttribute("usuarioActual", usuario);
        response.sendRedirect(request.getContextPath() + "/");
    }
}
