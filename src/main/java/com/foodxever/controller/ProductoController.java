package com.foodxever.controller;

import com.foodxever.dto.CategoriaOpcionDTO;
import com.foodxever.model.Establecimiento;
import com.foodxever.model.Producto;
import com.foodxever.model.Usuario;
import com.foodxever.service.CategoriaService;
import com.foodxever.service.EstablecimientoService;
import com.foodxever.service.ProductoService;
import com.foodxever.service.UsuarioService;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/productos")
public class ProductoController {
    private final ProductoService productoService;
    private final EstablecimientoService establecimientoService;
    private final CategoriaService categoriaService;
    private final UsuarioService usuarioService;

    public ProductoController(ProductoService productoService,
                              EstablecimientoService establecimientoService,
                              CategoriaService categoriaService,
                              UsuarioService usuarioService) {
        this.productoService = productoService;
        this.establecimientoService = establecimientoService;
        this.categoriaService = categoriaService;
        this.usuarioService = usuarioService;
    }

    @GetMapping
    public String listar(Model model, Authentication authentication) {
        prepararListado(model, usuarioAutenticado(authentication), null);
        return "productos";
    }

    @GetMapping("/nuevo")
    public String nuevo(Model model, Authentication authentication) {
        Producto producto = new Producto();
        producto.setActivo(true);
        Usuario usuario = usuarioAutenticado(authentication);
        List<Establecimiento> disponibles = establecimientosPermitidos(usuario);
        if (!disponibles.isEmpty()) producto.setEstablecimientoId(disponibles.get(0).getId());
        prepararFormulario(model, producto, false, disponibles);
        return "producto-form";
    }

    @PostMapping("/guardar")
    public String guardar(@ModelAttribute Producto producto, Model model, Authentication authentication) {
        Usuario usuario = usuarioAutenticado(authentication);
        if (usuario == null) return "redirect:/login";
        if (!"ADMIN".equalsIgnoreCase(usuario.getRol())) {
            Establecimiento propio = establecimientoService.buscarPorPropietario(usuario.getId())
                    .filter(Establecimiento::isActivo)
                    .orElseThrow(() -> new IllegalArgumentException("Tu cuenta no tiene un establecimiento activo asignado."));
            producto.setEstablecimientoId(propio.getId());
        }
        try {
            productoService.agregar(producto);
            return "redirect:/productos";
        } catch (IllegalArgumentException ex) {
            model.addAttribute("error", ex.getMessage());
            prepararFormulario(model, producto, false, establecimientosPermitidos(usuario));
            return "producto-form";
        }
    }

    @GetMapping("/detalle/{id}")
    public String detalle(@PathVariable Long id, Model model) {
        Optional<Producto> resultado = productoService.buscarPorId(id);
        if (resultado.isEmpty()) return "redirect:/productos";
        model.addAttribute("producto", resultado.get());
        return "producto-detalle";
    }

    @GetMapping("/editar/{id}")
    public String editar(@PathVariable Long id, Model model, Authentication authentication) {
        Optional<Producto> resultado = productoService.buscarPorId(id);
        if (resultado.isEmpty() || !puedeGestionar(resultado.get(), usuarioAutenticado(authentication))) {
            return "redirect:/productos?acceso=denegado";
        }
        prepararFormulario(model, resultado.get(), true,
                establecimientosPermitidos(usuarioAutenticado(authentication)));
        return "producto-form";
    }

    @PostMapping("/actualizar/{id}")
    public String actualizar(@PathVariable Long id, @ModelAttribute Producto producto,
                             Model model, Authentication authentication) {
        Usuario usuario = usuarioAutenticado(authentication);
        Optional<Producto> existente = productoService.buscarPorId(id);
        if (existente.isEmpty() || !puedeGestionar(existente.get(), usuario)) {
            return "redirect:/productos?acceso=denegado";
        }
        if (usuario != null && !"ADMIN".equalsIgnoreCase(usuario.getRol())) {
            producto.setEstablecimientoId(existente.get().getEstablecimientoId());
        }
        try {
            productoService.actualizar(id, producto);
            return "redirect:/productos";
        } catch (IllegalArgumentException ex) {
            producto.setId(id);
            model.addAttribute("error", ex.getMessage());
            prepararFormulario(model, producto, true, establecimientosPermitidos(usuario));
            return "producto-form";
        }
    }

    @PostMapping("/eliminar/{id}")
    public String eliminar(@PathVariable Long id, Authentication authentication) {
        Usuario usuario = usuarioAutenticado(authentication);
        Optional<Producto> existente = productoService.buscarPorId(id);
        if (existente.isPresent() && puedeGestionar(existente.get(), usuario)) productoService.eliminar(id);
        return "redirect:/productos";
    }

    @GetMapping("/buscar")
    public String buscar(@RequestParam(required = false) String nombre, Model model,
                         Authentication authentication) {
        prepararListado(model, usuarioAutenticado(authentication), nombre);
        return "productos";
    }

    private void prepararListado(Model model, Usuario usuario, String busqueda) {
        List<Producto> visibles = productosVisibles(usuario);
        if (busqueda != null && !busqueda.isBlank()) {
            String termino = busqueda.trim().toLowerCase(java.util.Locale.ROOT);
            visibles = visibles.stream()
                    .filter(producto -> producto.getNombre() != null
                            && producto.getNombre().toLowerCase(java.util.Locale.ROOT).contains(termino))
                    .toList();
        }

        boolean admin = usuario != null && "ADMIN".equalsIgnoreCase(usuario.getRol());
        boolean establecimiento = usuario != null && "ESTABLECIMIENTO".equalsIgnoreCase(usuario.getRol());
        model.addAttribute("productos", visibles);
        model.addAttribute("busqueda", busqueda);
        model.addAttribute("totalProductos", visibles.size());
        model.addAttribute("esAdmin", admin);
        model.addAttribute("esEstablecimiento", establecimiento);
        model.addAttribute("tituloProductos", admin ? "Gestión de productos"
                : establecimiento ? "Mis productos" : "Alimentos disponibles");
        model.addAttribute("descripcionProductos", admin
                ? "Administra las publicaciones y el inventario de todos los establecimientos."
                : establecimiento
                ? "Gestiona las ofertas y existencias de tu establecimiento."
                : "Explora ofertas activas con unidades disponibles para reservar.");
    }

    private List<Producto> productosVisibles(Usuario usuario) {
        List<Producto> todos = productoService.listar();
        if (usuario != null && "ADMIN".equalsIgnoreCase(usuario.getRol())) return todos;

        if (usuario != null && "ESTABLECIMIENTO".equalsIgnoreCase(usuario.getRol())) {
            Optional<Establecimiento> propio = establecimientoService.buscarPorPropietario(usuario.getId());
            if (propio.isEmpty()) return List.of();
            Long establecimientoId = propio.get().getId();
            return todos.stream()
                    .filter(producto -> producto.getEstablecimientoRef() != null
                            && establecimientoId.equals(producto.getEstablecimientoRef().getId()))
                    .toList();
        }

        return todos.stream()
                .filter(Producto::isActivo)
                .filter(producto -> producto.getStock() > 0)
                .filter(producto -> producto.getEstablecimientoRef() != null
                        && producto.getEstablecimientoRef().isActivo())
                .toList();
    }

    @GetMapping("/categorias-por-establecimiento/{establecimientoId}")
    @ResponseBody
    public List<CategoriaOpcionDTO> categoriasPorEstablecimiento(@PathVariable Long establecimientoId) {
        Optional<Establecimiento> establecimiento = establecimientoService.buscarPorId(establecimientoId);
        if (establecimiento.isEmpty()) return List.of();
        return categoriaService.listarPorTipoEstablecimiento(establecimiento.get().getCategoria()).stream()
                .map(categoria -> new CategoriaOpcionDTO(categoria.getId(), categoria.getNombre())).toList();
    }

    private Usuario usuarioAutenticado(Authentication authentication) {
        if (authentication == null) return null;
        return usuarioService.buscarPorCorreo(authentication.getName()).orElse(null);
    }

    private List<Establecimiento> establecimientosPermitidos(Usuario usuario) {
        if (usuario != null && "ADMIN".equalsIgnoreCase(usuario.getRol())) return establecimientoService.listar();
        if (usuario == null) return List.of();
        return establecimientoService.buscarPorPropietario(usuario.getId()).filter(Establecimiento::isActivo).stream().toList();
    }

    private boolean puedeGestionar(Producto producto, Usuario usuario) {
        if (usuario == null) return false;
        if ("ADMIN".equalsIgnoreCase(usuario.getRol())) return true;
        return "ESTABLECIMIENTO".equalsIgnoreCase(usuario.getRol())
                && producto.getEstablecimientoRef() != null
                && producto.getEstablecimientoRef().getPropietarioRef() != null
                && usuario.getId().equals(producto.getEstablecimientoRef().getPropietarioRef().getId());
    }

    private void prepararFormulario(Model model, Producto producto, boolean modoEdicion,
                                    List<Establecimiento> establecimientos) {
        model.addAttribute("producto", producto);
        model.addAttribute("modoEdicion", modoEdicion);
        model.addAttribute("establecimientos", establecimientos);
        model.addAttribute("categorias", categoriaService.listar());
    }
}
