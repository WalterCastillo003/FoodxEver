package com.foodxever.controller;

import com.foodxever.dto.ProductoOpcionDTO;
import com.foodxever.model.Establecimiento;
import com.foodxever.model.Producto;
import com.foodxever.model.Reserva;
import com.foodxever.model.Usuario;
import com.foodxever.service.EstablecimientoService;
import com.foodxever.service.ProductoService;
import com.foodxever.service.ReservaMailService;
import com.foodxever.service.ReservaService;
import com.foodxever.service.UsuarioService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/reservas")
public class ReservaController {
    private final ReservaService reservaService;
    private final ProductoService productoService;
    private final EstablecimientoService establecimientoService;
    private final UsuarioService usuarioService;
    private final ReservaMailService reservaMailService;

    public ReservaController(ReservaService reservaService, ProductoService productoService,
                             EstablecimientoService establecimientoService, UsuarioService usuarioService,
                             ReservaMailService reservaMailService) {
        this.reservaService = reservaService;
        this.productoService = productoService;
        this.establecimientoService = establecimientoService;
        this.usuarioService = usuarioService;
        this.reservaMailService = reservaMailService;
    }

    @GetMapping
    public String listar(Model model, Authentication authentication) {
        Usuario usuario = usuarioActual(authentication);
        model.addAttribute("reservas", reservasVisibles(usuario));
        model.addAttribute("esConsumidor", usuario != null && "CONSUMIDOR".equalsIgnoreCase(usuario.getRol()));
        return "reservas";
    }

    @GetMapping("/nueva")
    public String nueva(Model model, Authentication authentication,
                        @RequestParam(required = false) Long productoId) {
        Usuario usuario = usuarioActual(authentication);
        if (usuario == null || !"CONSUMIDOR".equalsIgnoreCase(usuario.getRol())) return "redirect:/login";
        Reserva reserva = new Reserva();
        reserva.setCantidad(1);
        reserva.setEstado("Pendiente");
        reserva.setCliente(usuario.getNombre());
        List<Establecimiento> establecimientos = establecimientoService.listar();
        List<Producto> productos = List.of();
        boolean productoPreseleccionado = false;

        if (productoId != null) {
            Producto seleccionado = productoService.buscarPorId(productoId).orElse(null);
            if (seleccionado != null && seleccionado.isActivo() && seleccionado.getStock() > 0
                    && seleccionado.getEstablecimientoRef() != null
                    && seleccionado.getEstablecimientoRef().isActivo()) {
                Long establecimientoId = seleccionado.getEstablecimientoRef().getId();
                reserva.setEstablecimientoId(establecimientoId);
                reserva.setProductoId(seleccionado.getId());
                productos = productoService.listarPorEstablecimiento(establecimientoId);
                productoPreseleccionado = productos.stream().anyMatch(p -> p.getId().equals(productoId));
            }
        }

        if (!productoPreseleccionado && !establecimientos.isEmpty()) {
            Long primeraId = establecimientos.get(0).getId();
            reserva.setEstablecimientoId(primeraId);
            productos = productoService.listarPorEstablecimiento(primeraId);
        }
        model.addAttribute("productoPreseleccionado", productoPreseleccionado);
        prepararFormulario(model, reserva, productos, false, establecimientos);
        return "reserva-form";
    }

    @PostMapping("/guardar")
    public String guardar(@ModelAttribute Reserva reserva, Authentication authentication,
                          RedirectAttributes redirect) {
        Usuario usuario = usuarioActual(authentication);
        if (usuario == null || !"CONSUMIDOR".equalsIgnoreCase(usuario.getRol())) return "redirect:/login";
        try {
            reserva.setUsuarioRef(usuario);
            reserva.setCliente(usuario.getNombre());
            Reserva guardada = reservaService.agregar(reserva);
            reservaMailService.notificarReserva(guardada);
            redirect.addFlashAttribute("mensaje", "Tu reserva se registró correctamente.");
            return "redirect:/reservas";
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
            if (reserva.getProductoId() != null) redirect.addAttribute("productoId", reserva.getProductoId());
            return "redirect:/reservas/nueva";
        }
    }

    @GetMapping("/detalle/{id}")
    public String detalle(@PathVariable Long id, Model model, Authentication authentication) {
        Optional<Reserva> resultado = reservaService.buscarPorId(id);
        if (resultado.isEmpty() || !puedeVer(resultado.get(), usuarioActual(authentication))) {
            return "redirect:/reservas?acceso=denegado";
        }
        model.addAttribute("reserva", resultado.get());
        return "reserva-detalle";
    }

    @GetMapping("/editar/{id}")
    public String editar(@PathVariable Long id, Model model) {
        Optional<Reserva> resultado = reservaService.buscarPorId(id);
        if (resultado.isEmpty()) return "redirect:/reservas";
        Reserva reserva = resultado.get();
        Long establecimientoId = reserva.getEstablecimientoId();
        List<Producto> productos = new ArrayList<>(establecimientoId == null
                ? productoService.listar() : productoService.listarPorEstablecimiento(establecimientoId));
        if (reserva.getProductoId() != null && productos.stream().noneMatch(p -> p.getId().equals(reserva.getProductoId()))) {
            productoService.buscarPorId(reserva.getProductoId()).ifPresent(productos::add);
        }
        prepararFormulario(model, reserva, productos, true, establecimientoService.listar());
        return "reserva-form";
    }

    @PostMapping("/actualizar/{id}")
    public String actualizar(@PathVariable Long id, @ModelAttribute Reserva reserva, RedirectAttributes redirect) {
        try {
            if (!reservaService.actualizar(id, reserva)) redirect.addFlashAttribute("error", "No se encontró la reserva.");
            else redirect.addFlashAttribute("mensaje", "La reserva se actualizó y el inventario fue ajustado.");
        } catch (IllegalArgumentException ex) {
            redirect.addFlashAttribute("error", ex.getMessage());
        }
        return "redirect:/reservas";
    }

    @PostMapping("/eliminar/{id}")
    public String eliminar(@PathVariable Long id, RedirectAttributes redirect) {
        if (!reservaService.eliminar(id)) redirect.addFlashAttribute("error", "No se puede eliminar la reserva porque tiene pagos o reseñas asociados.");
        else redirect.addFlashAttribute("mensaje", "La reserva se eliminó y, si estaba pendiente, se devolvió el inventario.");
        return "redirect:/reservas";
    }

    @GetMapping("/buscar")
    public String buscar(@RequestParam(required = false) String cliente, Model model, Authentication authentication) {
        Usuario usuario = usuarioActual(authentication);
        List<Reserva> filtradas = reservasVisibles(usuario).stream()
                .filter(r -> cliente == null || cliente.isBlank()
                        || r.getCliente().toLowerCase(java.util.Locale.ROOT).contains(cliente.trim().toLowerCase(java.util.Locale.ROOT)))
                .toList();
        model.addAttribute("reservas", filtradas);
        model.addAttribute("busqueda", cliente);
        return "reservas";
    }

    @PostMapping("/completar/{id}")
    public String completar(@PathVariable Long id, Authentication authentication, RedirectAttributes redirect) {
        Optional<Reserva> resultado = reservaService.buscarPorId(id);
        Usuario usuario = usuarioActual(authentication);
        if (resultado.isPresent() && puedeGestionarReserva(resultado.get(), usuario)) {
            try { reservaService.cambiarEstado(id, "Completada"); }
            catch (IllegalArgumentException ex) { redirect.addFlashAttribute("error", ex.getMessage()); }
        } else {
            redirect.addFlashAttribute("error", "No tienes permiso para gestionar esta reserva.");
        }
        return "redirect:/reservas";
    }

    @PostMapping("/cancelar/{id}")
    public String cancelar(@PathVariable Long id, Authentication authentication, RedirectAttributes redirect) {
        Optional<Reserva> resultado = reservaService.buscarPorId(id);
        Usuario usuario = usuarioActual(authentication);
        if (resultado.isPresent() && puedeCancelar(resultado.get(), usuario)) {
            try { reservaService.cambiarEstado(id, "Cancelada"); }
            catch (IllegalArgumentException ex) { redirect.addFlashAttribute("error", ex.getMessage()); }
        } else {
            redirect.addFlashAttribute("error", "No tienes permiso para cancelar esta reserva.");
        }
        return "redirect:/reservas";
    }

    @GetMapping("/productos-por-establecimiento/{establecimientoId}")
    @ResponseBody
    public List<ProductoOpcionDTO> productosPorEstablecimiento(@PathVariable Long establecimientoId) {
        return productoService.listarPorEstablecimiento(establecimientoId).stream()
                .map(producto -> new ProductoOpcionDTO(producto.getId(), producto.getNombre(),
                        producto.getPrecio(), producto.getStock())).toList();
    }

    private void prepararFormulario(Model model, Reserva reserva, List<Producto> productos,
                                    boolean modoEdicion, List<Establecimiento> establecimientos) {
        model.addAttribute("reserva", reserva);
        model.addAttribute("productos", productos);
        model.addAttribute("establecimientos", establecimientos);
        model.addAttribute("modoEdicion", modoEdicion);
    }

    private Usuario usuarioActual(Authentication authentication) {
        return authentication == null ? null : usuarioService.buscarPorCorreo(authentication.getName()).orElse(null);
    }

    private List<Reserva> reservasVisibles(Usuario usuario) {
        if (usuario == null) return List.of();
        if ("ADMIN".equalsIgnoreCase(usuario.getRol())) return reservaService.listar();
        if ("ESTABLECIMIENTO".equalsIgnoreCase(usuario.getRol())) return reservaService.listarPorEstablecimientoPropietario(usuario.getId());
        return reservaService.listarPorUsuario(usuario.getId());
    }

    private boolean puedeVer(Reserva reserva, Usuario usuario) {
        if (usuario == null) return false;
        if ("ADMIN".equalsIgnoreCase(usuario.getRol())) return true;
        if ("CONSUMIDOR".equalsIgnoreCase(usuario.getRol())) {
            return reserva.getUsuarioRef() != null && usuario.getId().equals(reserva.getUsuarioRef().getId());
        }
        return esPropietarioDelProducto(reserva, usuario);
    }

    private boolean puedeGestionarReserva(Reserva reserva, Usuario usuario) {
        return usuario != null && ("ADMIN".equalsIgnoreCase(usuario.getRol())
                || ("ESTABLECIMIENTO".equalsIgnoreCase(usuario.getRol()) && esPropietarioDelProducto(reserva, usuario)));
    }

    private boolean puedeCancelar(Reserva reserva, Usuario usuario) {
        if (usuario == null) return false;
        if ("ADMIN".equalsIgnoreCase(usuario.getRol())) return true;
        if ("CONSUMIDOR".equalsIgnoreCase(usuario.getRol())) {
            return reserva.getUsuarioRef() != null && usuario.getId().equals(reserva.getUsuarioRef().getId());
        }
        return esPropietarioDelProducto(reserva, usuario);
    }

    private boolean esPropietarioDelProducto(Reserva reserva, Usuario usuario) {
        return reserva.getProductoRef() != null
                && reserva.getProductoRef().getEstablecimientoRef() != null
                && reserva.getProductoRef().getEstablecimientoRef().getPropietarioRef() != null
                && usuario.getId().equals(reserva.getProductoRef().getEstablecimientoRef().getPropietarioRef().getId());
    }
}
