package com.foodxever.config;

import com.foodxever.model.Usuario;
import com.foodxever.repository.UsuarioRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
public class FoodxEverUserDetailsService implements UserDetailsService {
    private final UsuarioRepository usuarioRepository;

    public FoodxEverUserDetailsService(UsuarioRepository usuarioRepository) {
        this.usuarioRepository = usuarioRepository;
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String correo) throws UsernameNotFoundException {
        Usuario usuario = usuarioRepository.findByCorreoIgnoreCase(correo == null ? "" : correo.trim())
                .orElseThrow(() -> new UsernameNotFoundException("No existe una cuenta con ese correo."));
        String rol = usuario.getRol();
        if (rol == null || rol.isBlank()) {
            throw new UsernameNotFoundException("La cuenta no tiene un rol válido.");
        }
        return User.withUsername(usuario.getCorreo().toLowerCase(Locale.ROOT))
                .password(usuario.getContrasena())
                .roles(rol.trim().toUpperCase(Locale.ROOT))
                .disabled(!usuario.isHabilitado())
                .build();
    }
}
