package com.foodxever.controller;

import com.foodxever.dto.EstablecimientoApiDTO;
import com.foodxever.dto.ProductoApiDTO;
import com.foodxever.dto.ReservaApiDTO;
import com.foodxever.dto.ReservaApiRequest;
import com.foodxever.model.Reserva;
import com.foodxever.model.Usuario;
import com.foodxever.service.EstablecimientoService;
import com.foodxever.service.ProductoService;
import com.foodxever.service.ReservaMailService;
import com.foodxever.service.ReservaService;
import com.foodxever.service.UsuarioService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api")
public class FoodxEverApiController {
    private final ProductoService productoService;
    private final EstablecimientoService establecimientoService;
    private final ReservaService reservaService;
    private final UsuarioService usuarioService;
    private final ReservaMailService mailService;

    public FoodxEverApiController(ProductoService productoService, EstablecimientoService establecimientoService,
                                  ReservaService reservaService, UsuarioService usuarioService,
                                  ReservaMailService mailService) {
        this.productoService = productoService;
        this.establecimientoService = establecimientoService;
        this.reservaService = reservaService;
        this.usuarioService = usuarioService;
        this.mailService = mailService;
    }

    @GetMapping("/productos")
    public List<ProductoApiDTO> productos() {
        return productoService.listar().stream()
                .filter(p -> p.isActivo() && p.getStock() > 0)
                .map(p -> new ProductoApiDTO(p.getId(), p.getNombre(), p.getCategoria(), p.getEstablecimientoNombre(),
                        p.getPrecio(), p.getPrecioOriginal(), p.getStock(), p.isActivo()))
                .toList();
    }

    @GetMapping("/productos/{id}")
    public ResponseEntity<?> producto(@PathVariable Long id) {
        return productoService.buscarPorId(id)
                .filter(p -> p.isActivo() && p.getStock() > 0)
                .<ResponseEntity<?>>map(p -> ResponseEntity.ok(new ProductoApiDTO(p.getId(), p.getNombre(),
                        p.getCategoria(), p.getEstablecimientoNombre(), p.getPrecio(), p.getPrecioOriginal(),
                        p.getStock(), p.isActivo())))
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @GetMapping("/establecimientos")
    public List<EstablecimientoApiDTO> establecimientos() {
        return establecimientoService.listar().stream()
                .map(e -> new EstablecimientoApiDTO(e.getId(), e.getNombre(), e.getDireccion(),
                        e.getCategoria(), e.getTelefono(), e.getCorreo()))
                .toList();
    }

    @PostMapping("/reservas")
    public ResponseEntity<?> crearReserva(@RequestBody ReservaApiRequest request, Authentication authentication) {
        if (request == null || request.productoId() == null || request.cantidad() <= 0) {
            return ResponseEntity.badRequest().body(Map.of("error", "Envía un productoId válido y una cantidad mayor que cero."));
        }
        Usuario usuario = usuarioService.buscarPorCorreo(authentication.getName()).orElse(null);
        if (usuario == null || !"CONSUMIDOR".equalsIgnoreCase(usuario.getRol())) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Solo un consumidor autenticado puede reservar."));
        }
        try {
            Reserva reserva = new Reserva();
            reserva.setProductoId(request.productoId());
            reserva.setCantidad(request.cantidad());
            reserva.setUsuarioRef(usuario);
            reserva.setCliente(usuario.getNombre());
            Reserva guardada = reservaService.agregar(reserva);
            mailService.notificarReserva(guardada);
            ReservaApiDTO respuesta = convertir(guardada);
            return ResponseEntity.created(URI.create("/api/reservas/" + guardada.getId())).body(respuesta);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
        }
    }

    @GetMapping("/reservas/{id}")
    public ResponseEntity<?> detalleReserva(@PathVariable Long id, Authentication authentication) {
        Usuario usuario = usuarioService.buscarPorCorreo(authentication.getName()).orElse(null);
        if (usuario == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        Optional<Reserva> resultado = reservaService.buscarPorId(id);
        if (resultado.isEmpty()) return ResponseEntity.notFound().build();
        Reserva reserva = resultado.get();
        boolean esAdmin = "ADMIN".equalsIgnoreCase(usuario.getRol());
        boolean esPropietario = reserva.getUsuarioRef() != null
                && usuario.getId().equals(reserva.getUsuarioRef().getId());
        if (!esAdmin && !esPropietario) return ResponseEntity.notFound().build();
        return ResponseEntity.ok(convertir(reserva));
    }

    @GetMapping("/reservas/mias")
    public ResponseEntity<?> misReservas(Authentication authentication) {
        Usuario usuario = usuarioService.buscarPorCorreo(authentication.getName()).orElse(null);
        if (usuario == null) return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
        return ResponseEntity.ok(reservaService.listarPorUsuario(usuario.getId()).stream().map(this::convertir).toList());
    }

    private ReservaApiDTO convertir(Reserva reserva) {
        String establecimiento = reserva.getProductoRef() == null ? null : reserva.getProductoRef().getEstablecimientoNombre();
        return new ReservaApiDTO(reserva.getId(), reserva.getCliente(), reserva.getProductoNombre(),
                establecimiento, reserva.getCantidad(), reserva.getTotal(), reserva.getEstado(), reserva.getFechaCreacion());
    }
}
