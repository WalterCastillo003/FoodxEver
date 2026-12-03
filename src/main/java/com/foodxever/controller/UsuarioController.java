package com.foodxever.controller;

import com.foodxever.model.Usuario;
import com.foodxever.service.UsuarioService;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;

@Controller
public class UsuarioController {
    private final UsuarioService usuarioService;

    public UsuarioController(UsuarioService usuarioService) {
        this.usuarioService = usuarioService;
    }

    @GetMapping("/login")
    public String login(HttpSession session) {
        return session.getAttribute("usuarioActual") != null ? "redirect:/" : "login";
    }

    // POST /login lo procesa Spring Security mediante el formulario de correo y contraseña.

    @GetMapping("/registro")
    public String registro(Model model, HttpSession session) {
        if (session.getAttribute("usuarioActual") != null) return "redirect:/";
        model.addAttribute("usuario", new Usuario());
        return "registro";
    }

    @PostMapping("/registro")
    public String procesarRegistro(@ModelAttribute Usuario usuario, Model model) {
        if (usuario.getNombre() == null || usuario.getNombre().isBlank()
                || usuario.getNombre().trim().length() > 100
                || usuario.getCorreo() == null
                || !usuario.getCorreo().trim().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
                || usuario.getContrasena() == null || usuario.getContrasena().length() < 8
                || usuario.getContrasena().length() > 72) {
            model.addAttribute("error", "Completa los datos. La contraseña debe tener entre 8 y 72 caracteres.");
            model.addAttribute("usuario", usuario);
            return "registro";
        }
        if (usuarioService.existeCorreo(usuario.getCorreo())) {
            model.addAttribute("error", "Ya existe una cuenta con ese correo.");
            model.addAttribute("usuario", usuario);
            return "registro";
        }
        // El registro público solo crea consumidores. ADMIN crea y vincula las cuentas de establecimientos.
        usuario.setRol("CONSUMIDOR");
        usuario.setNombreEstablecimiento(null);
        usuarioService.agregar(usuario);
        return "redirect:/login?registro";
    }

    @GetMapping("/perfil")
    public String perfil(HttpSession session, Model model) {
        Object valor = session.getAttribute("usuarioActual");
        if (!(valor instanceof Usuario usuario)) return "redirect:/login";
        model.addAttribute("usuario", usuario);
        return "perfil";
    }

    // POST /logout lo procesa Spring Security y también invalida la sesión.
}
