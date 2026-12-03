package com.foodxever.controller;

import com.foodxever.service.EstablecimientoService;
import com.foodxever.service.ProductoService;
import com.foodxever.service.ReservaService;
import com.foodxever.service.UsuarioService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class AdminHomeController {

    private final ProductoService productoService;
    private final EstablecimientoService establecimientoService;
    private final ReservaService reservaService;
    private final UsuarioService usuarioService;

    public AdminHomeController(ProductoService productoService,
                               EstablecimientoService establecimientoService,
                               ReservaService reservaService,
                               UsuarioService usuarioService) {
        this.productoService = productoService;
        this.establecimientoService = establecimientoService;
        this.reservaService = reservaService;
        this.usuarioService = usuarioService;
    }

    @GetMapping("/administracion")
    public String inicio(Model model) {
        model.addAttribute("totalProductos", productoService.contar());
        model.addAttribute("productosActivos", productoService.contarActivos());
        model.addAttribute("totalEstablecimientos", establecimientoService.contar());
        model.addAttribute("totalReservas", reservaService.contar());
        model.addAttribute("reservasPendientes", reservaService.contarPorEstado("Pendiente"));
        model.addAttribute("totalUsuarios", usuarioService.listar().size());
        model.addAttribute("reservasRecientes", reservaService.listar().stream().limit(6).toList());
        return "admin/inicio";
    }
}
