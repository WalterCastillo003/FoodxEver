package com.foodxever.controller;

import com.foodxever.model.Producto;
import com.foodxever.model.Reserva;
import com.foodxever.service.EstablecimientoService;
import com.foodxever.service.ProductoService;
import com.foodxever.service.ReservaService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

import java.util.Comparator;
import java.util.List;

@Controller
public class InicioController {

    private final ProductoService productoService;
    private final EstablecimientoService establecimientoService;
    private final ReservaService reservaService;

    public InicioController(ProductoService productoService,
                            EstablecimientoService establecimientoService,
                            ReservaService reservaService) {
        this.productoService = productoService;
        this.establecimientoService = establecimientoService;
        this.reservaService = reservaService;
    }

    @GetMapping("/")
    public String inicio(Model model) {
        List<Producto> disponibles = productoService.listar().stream()
                .filter(Producto::isActivo)
                .filter(producto -> producto.getStock() > 0)
                .filter(producto -> producto.getEstablecimientoRef() != null
                        && producto.getEstablecimientoRef().isActivo())
                .sorted(Comparator
                        .comparingDouble(InicioController::porcentajeDescuento).reversed()
                        .thenComparing(Producto::getNombre, String.CASE_INSENSITIVE_ORDER))
                .toList();

        List<Reserva> reservasCompletadas = reservaService.listar().stream()
                .filter(reserva -> "Completada".equalsIgnoreCase(reserva.getEstado()))
                .toList();

        long unidadesEntregadas = reservasCompletadas.stream()
                .mapToLong(Reserva::getCantidad)
                .sum();

        model.addAttribute("productosDestacados", disponibles.stream().limit(3).toList());
        model.addAttribute("totalProductosDisponibles", disponibles.size());
        model.addAttribute("totalEstablecimientosActivos", establecimientoService.listar().size());
        model.addAttribute("totalReservasCompletadas", reservasCompletadas.size());
        model.addAttribute("totalUnidadesRescatadas", unidadesEntregadas);

        return "index";
    }

    private static double porcentajeDescuento(Producto producto) {
        if (producto.getPrecioOriginal() <= 0 || producto.getPrecioOriginal() <= producto.getPrecio()) {
            return 0;
        }
        return (producto.getPrecioOriginal() - producto.getPrecio()) / producto.getPrecioOriginal();
    }
}
