package com.foodxever.controller;

import com.foodxever.service.CuentaEstablecimientoService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class CuentaActivacionController {
    private final CuentaEstablecimientoService cuentaService;

    public CuentaActivacionController(CuentaEstablecimientoService cuentaService) {
        this.cuentaService = cuentaService;
    }

    @GetMapping("/activar-cuenta")
    public String mostrarFormulario(@RequestParam(required = false) String token, Model model) {
        boolean valido = cuentaService.tokenValido(token);
        model.addAttribute("token", token);
        model.addAttribute("tokenValido", valido);
        if (!valido) {
            model.addAttribute("error", "El enlace no es válido, ya fue utilizado o ha vencido. Solicita uno nuevo al administrador.");
        }
        return "activar-cuenta";
    }

    @PostMapping("/activar-cuenta")
    public String activar(@RequestParam String token,
                          @RequestParam String contrasena,
                          @RequestParam String confirmarContrasena,
                          Model model,
                          RedirectAttributes redirect) {
        if (contrasena == null || !contrasena.equals(confirmarContrasena)) {
            model.addAttribute("token", token);
            model.addAttribute("tokenValido", cuentaService.tokenValido(token));
            model.addAttribute("error", "Las contraseñas no coinciden.");
            return "activar-cuenta";
        }
        try {
            cuentaService.activarCuenta(token, contrasena);
            redirect.addFlashAttribute("mensaje", "Tu cuenta está activada. Ya puedes iniciar sesión en FoodxEver.");
            return "redirect:/login?activada";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("token", token);
            model.addAttribute("tokenValido", cuentaService.tokenValido(token));
            model.addAttribute("error", ex.getMessage());
            return "activar-cuenta";
        }
    }
}
