package com.foodxever.controller;

import com.foodxever.dto.ResultadoCuentaEstablecimiento;
import com.foodxever.model.Establecimiento;
import com.foodxever.model.Usuario;
import com.foodxever.model.Producto;
import com.foodxever.model.Reserva;
import com.foodxever.service.CuentaEstablecimientoService;
import com.foodxever.service.EstablecimientoService;
import com.foodxever.service.UsuarioService;
import com.foodxever.service.ProductoService;
import com.foodxever.service.ReservaService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;
import java.util.Comparator;

@Controller
@RequestMapping("/establecimientos")
public class EstablecimientoController {
    private final EstablecimientoService establecimientoService;
    private final UsuarioService usuarioService;
    private final CuentaEstablecimientoService cuentaEstablecimientoService;
    private final ProductoService productoService;
    private final ReservaService reservaService;

    public EstablecimientoController(EstablecimientoService establecimientoService, UsuarioService usuarioService,
                                     CuentaEstablecimientoService cuentaEstablecimientoService,
                                     ProductoService productoService, ReservaService reservaService) {
        this.establecimientoService = establecimientoService;
        this.usuarioService = usuarioService;
        this.cuentaEstablecimientoService = cuentaEstablecimientoService;
        this.productoService = productoService;
        this.reservaService = reservaService;
    }

    @GetMapping("/mi-panel")
    public String miPanel(Model model, Authentication authentication) {
        Usuario usuarioActual = usuario(authentication);
        if (usuarioActual == null || !"ESTABLECIMIENTO".equalsIgnoreCase(usuarioActual.getRol())) {
            return "redirect:/login";
        }

        Establecimiento propio = establecimientoService.buscarPorPropietario(usuarioActual.getId())
                .filter(Establecimiento::isActivo)
                .orElse(null);
        if (propio == null) return "redirect:/establecimientos?negocio=no-asignado";

        List<Producto> productos = productoService.listar().stream()
                .filter(producto -> producto.getEstablecimientoRef() != null
                        && propio.getId().equals(producto.getEstablecimientoRef().getId()))
                .sorted(Comparator.comparing(Producto::getId).reversed())
                .toList();
        List<Reserva> reservas = reservaService.listarPorEstablecimientoPropietario(usuarioActual.getId());
        List<Reserva> recientes = reservas.stream().limit(5).toList();

        model.addAttribute("establecimiento", propio);
        model.addAttribute("productos", productos.stream().limit(5).toList());
        model.addAttribute("totalProductos", productos.size());
        model.addAttribute("productosActivos", productos.stream().filter(Producto::isActivo).count());
        model.addAttribute("stockTotal", productos.stream().mapToInt(Producto::getStock).sum());
        model.addAttribute("reservasPendientes", reservas.stream().filter(r -> "Pendiente".equalsIgnoreCase(r.getEstado())).count());
        model.addAttribute("reservasCompletadas", reservas.stream().filter(r -> "Completada".equalsIgnoreCase(r.getEstado())).count());
        model.addAttribute("reservasRecientes", recientes);
        return "establecimiento-panel";
    }

    @GetMapping
    public String listar(Model model) {
        model.addAttribute("establecimientos", establecimientoService.listar());
        return "establecimientos";
    }

    @GetMapping("/nuevo")
    public String nuevo(Model model) {
        model.addAttribute("establecimiento", new Establecimiento());
        model.addAttribute("modoEdicion", false);
        return "establecimiento-form";
    }

    @PostMapping("/guardar")
    public String guardar(@ModelAttribute Establecimiento establecimiento, Model model,
                          RedirectAttributes redirect) {
        try {
            ResultadoCuentaEstablecimiento resultado = cuentaEstablecimientoService
                    .crearEstablecimientoConCuenta(establecimiento);
            redirect.addFlashAttribute("mensaje", "El establecimiento y su cuenta responsable se crearon correctamente.");
            if (resultado.correoEnviado()) {
                redirect.addFlashAttribute("correoInfo", "Se envió un enlace de activación a "
                        + resultado.establecimiento().getCorreo() + ". El enlace vence en 24 horas.");
            } else {
                redirect.addFlashAttribute("advertenciaCorreo", "La cuenta quedó creada, pero no se pudo enviar el enlace. "
                        + "Configura MAIL_ENABLED, MAIL_USERNAME, MAIL_PASSWORD y MAIL_FROM; luego usa la opción de reenviar activación.");
            }
            return "redirect:/establecimientos";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("establecimiento", establecimiento);
            model.addAttribute("modoEdicion", false);
            model.addAttribute("error", ex.getMessage());
            return "establecimiento-form";
        }
    }

    @PostMapping("/{id}/cuenta")
    public String crearOReenviarCuenta(@PathVariable Long id, RedirectAttributes redirect) {
        try {
            ResultadoCuentaEstablecimiento resultado = cuentaEstablecimientoService.crearOReenviarCuenta(id);
            if (resultado.correoEnviado()) {
                redirect.addFlashAttribute("correoInfo", "Se envió el enlace de activación a "
                        + resultado.establecimiento().getPropietarioRef().getCorreo() + ". El enlace vence en 24 horas.");
            } else {
                redirect.addFlashAttribute("advertenciaCorreo", "La cuenta quedó preparada, pero no se envió el correo. "
                        + "Revisa la configuración SMTP y vuelve a usar esta opción para enviar un enlace nuevo.");
            }
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/establecimientos";
    }

    @GetMapping("/detalle/{id}")
    public String detalle(@PathVariable Long id, Model model) {
        Optional<Establecimiento> resultado = establecimientoService.buscarPorId(id);
        if (resultado.isEmpty()) return "redirect:/establecimientos";
        model.addAttribute("establecimiento", resultado.get());
        return "establecimiento-detalle";
    }

    @GetMapping("/editar/{id}")
    public String editar(@PathVariable Long id, Model model, Authentication authentication) {
        Optional<Establecimiento> resultado = establecimientoService.buscarPorId(id);
        if (resultado.isEmpty() || !puedeGestionar(resultado.get(), usuario(authentication))) {
            return "redirect:/establecimientos?acceso=denegado";
        }
        model.addAttribute("establecimiento", resultado.get());
        model.addAttribute("modoEdicion", true);
        return "establecimiento-form";
    }

    @PostMapping("/actualizar/{id}")
    public String actualizar(@PathVariable Long id, @ModelAttribute Establecimiento establecimiento,
                             Authentication authentication) {
        Optional<Establecimiento> existente = establecimientoService.buscarPorId(id);
        if (existente.isPresent() && puedeGestionar(existente.get(), usuario(authentication))) {
            establecimientoService.actualizar(id, establecimiento);
        }
        return "redirect:/establecimientos";
    }

    @PostMapping("/eliminar/{id}")
    public String eliminar(@PathVariable Long id) {
        establecimientoService.eliminar(id);
        return "redirect:/establecimientos";
    }

    @GetMapping("/buscar")
    public String buscar(@RequestParam(required = false) String nombre, Model model) {
        List<Establecimiento> establecimientos = establecimientoService.buscarPorNombre(nombre);
        model.addAttribute("establecimientos", establecimientos);
        model.addAttribute("busqueda", nombre);
        return "establecimientos";
    }

    private Usuario usuario(Authentication authentication) {
        return authentication == null ? null : usuarioService.buscarPorCorreo(authentication.getName()).orElse(null);
    }

    private boolean puedeGestionar(Establecimiento establecimiento, Usuario usuario) {
        if (usuario == null) return false;
        if ("ADMIN".equalsIgnoreCase(usuario.getRol())) return true;
        return "ESTABLECIMIENTO".equalsIgnoreCase(usuario.getRol())
                && establecimiento.getPropietarioRef() != null
                && usuario.getId().equals(establecimiento.getPropietarioRef().getId());
    }
}
