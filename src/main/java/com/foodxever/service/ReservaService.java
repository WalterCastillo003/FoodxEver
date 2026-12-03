package com.foodxever.service;

import com.foodxever.model.HistorialReserva;
import com.foodxever.model.Producto;
import com.foodxever.model.Reserva;
import com.foodxever.repository.HistorialReservaRepository;
import com.foodxever.repository.PagoRepository;
import com.foodxever.repository.ProductoRepository;
import com.foodxever.repository.ResenaRepository;
import com.foodxever.repository.ReservaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class ReservaService {
    private final ReservaRepository reservaRepository;
    private final HistorialReservaRepository historialRepository;
    private final PagoRepository pagoRepository;
    private final ResenaRepository resenaRepository;
    private final ProductoRepository productoRepository;

    public ReservaService(ReservaRepository reservaRepository,
                          HistorialReservaRepository historialRepository,
                          PagoRepository pagoRepository,
                          ResenaRepository resenaRepository,
                          ProductoRepository productoRepository) {
        this.reservaRepository = reservaRepository;
        this.historialRepository = historialRepository;
        this.pagoRepository = pagoRepository;
        this.resenaRepository = resenaRepository;
        this.productoRepository = productoRepository;
    }

    public List<Reserva> listar() { return reservaRepository.findAllByOrderByIdDesc(); }
    public List<Reserva> listarPorUsuario(Long usuarioId) { return reservaRepository.findByUsuarioRef_IdOrderByIdDesc(usuarioId); }
    public List<Reserva> listarPorEstablecimientoPropietario(Long usuarioId) {
        return reservaRepository.findByProductoRef_EstablecimientoRef_PropietarioRef_IdOrderByIdDesc(usuarioId);
    }

    /** Crea una reserva y descuenta stock en la misma transacción. */
    @Transactional
    public Reserva agregar(Reserva reserva) {
        if (reserva.getProductoId() == null) throw new IllegalArgumentException("Selecciona un producto válido.");
        if (reserva.getCantidad() <= 0) throw new IllegalArgumentException("La cantidad debe ser mayor que cero.");
        Producto producto = productoRepository.findByIdConBloqueo(reserva.getProductoId())
                .orElseThrow(() -> new IllegalArgumentException("El producto seleccionado no existe."));
        if (!producto.isActivo()) throw new IllegalArgumentException("El producto ya no está disponible.");
        if (reserva.getCantidad() > producto.getStock()) {
            throw new IllegalArgumentException("Stock insuficiente. Unidades disponibles: " + producto.getStock() + ".");
        }
        if (reserva.getUsuarioRef() == null) throw new IllegalArgumentException("Debes iniciar sesión para reservar.");

        producto.setStock(producto.getStock() - reserva.getCantidad());
        reserva.setProductoRef(producto);
        reserva.setProductoNombre(producto.getNombre());
        reserva.setTotal(redondear(producto.getPrecio() * reserva.getCantidad()));
        reserva.setCliente(reserva.getUsuarioRef().getNombre());
        reserva.setEstado("Pendiente");
        reserva.setInventarioDescontado(true);

        Reserva guardada = reservaRepository.save(reserva);
        historialRepository.save(new HistorialReserva(guardada, null, guardada.getEstado(), "Reserva creada; inventario descontado"));
        return guardada;
    }

    public Optional<Reserva> buscarPorId(Long id) { return reservaRepository.findById(id); }

    public List<Reserva> buscarPorCliente(String cliente) {
        if (cliente == null || cliente.isBlank()) return listar();
        return reservaRepository.findByClienteContainingIgnoreCaseOrderByIdDesc(cliente.trim());
    }

    public List<Reserva> buscarPorProducto(String producto) {
        if (producto == null || producto.isBlank()) return listar();
        return reservaRepository.findByProductoNombreContainingIgnoreCaseOrderByIdDesc(producto.trim());
    }

    /** Ajusta inventario si un administrador modifica una reserva pendiente. */
    @Transactional
    public boolean actualizar(Long id, Reserva actualizada) {
        Reserva actual = reservaRepository.findByIdConBloqueo(id).orElse(null);
        if (actual == null) return false;
        if (!"Pendiente".equalsIgnoreCase(actual.getEstado())) {
            throw new IllegalArgumentException("Solo se pueden editar reservas pendientes.");
        }
        if (actualizada.getProductoId() == null || actualizada.getCantidad() <= 0) {
            throw new IllegalArgumentException("Selecciona un producto y una cantidad válida.");
        }

        Long productoAnteriorId = actual.getProductoRef().getId();
        Long productoNuevoId = actualizada.getProductoId();
        List<Long> ids = new ArrayList<>(List.of(productoAnteriorId, productoNuevoId));
        ids = ids.stream().distinct().sorted(Comparator.naturalOrder()).toList();
        Map<Long, Producto> productosBloqueados = new LinkedHashMap<>();
        for (Long productoId : ids) {
            Producto p = productoRepository.findByIdConBloqueo(productoId)
                    .orElseThrow(() -> new IllegalArgumentException("No se encontró uno de los productos de la reserva."));
            productosBloqueados.put(productoId, p);
        }

        Producto anterior = productosBloqueados.get(productoAnteriorId);
        Producto nuevo = productosBloqueados.get(productoNuevoId);
        if (actual.isInventarioDescontado()) {
            anterior.setStock(anterior.getStock() + actual.getCantidad());
        }
        if (!nuevo.isActivo()) throw new IllegalArgumentException("El producto nuevo no está disponible.");
        if (actualizada.getCantidad() > nuevo.getStock()) {
            throw new IllegalArgumentException("Stock insuficiente. Unidades disponibles: " + nuevo.getStock() + ".");
        }
        nuevo.setStock(nuevo.getStock() - actualizada.getCantidad());

        actual.setProductoRef(nuevo);
        actual.setProductoNombre(nuevo.getNombre());
        actual.setCantidad(actualizada.getCantidad());
        actual.setTotal(redondear(nuevo.getPrecio() * actualizada.getCantidad()));
        actual.setInventarioDescontado(true);
        Reserva guardada = reservaRepository.save(actual);
        historialRepository.save(new HistorialReserva(guardada, "Pendiente", "Pendiente", "Reserva editada; inventario ajustado"));
        return true;
    }

    @Transactional
    public boolean cambiarEstado(Long id, String estado) {
        Reserva reserva = reservaRepository.findByIdConBloqueo(id).orElse(null);
        if (reserva == null) return false;
        if (estado == null || estado.isBlank()) return true;
        String nuevoEstado = normalizarEstado(estado);
        String anterior = reserva.getEstado();
        if (anterior.equalsIgnoreCase(nuevoEstado)) return true;
        if (!"Pendiente".equalsIgnoreCase(anterior)) {
            throw new IllegalArgumentException("Una reserva completada o cancelada no puede cambiar de estado nuevamente.");
        }
        if ("Cancelada".equalsIgnoreCase(nuevoEstado) && reserva.isInventarioDescontado()) {
            Producto producto = productoRepository.findByIdConBloqueo(reserva.getProductoRef().getId())
                    .orElseThrow(() -> new IllegalStateException("No se pudo recuperar el producto de la reserva."));
            producto.setStock(producto.getStock() + reserva.getCantidad());
            reserva.setInventarioDescontado(false);
        }
        reserva.setEstado(nuevoEstado);
        Reserva guardada = reservaRepository.save(reserva);
        historialRepository.save(new HistorialReserva(guardada, anterior, nuevoEstado,
                "Cambio de estado de reserva" + ("Cancelada".equals(nuevoEstado) ? "; inventario devuelto cuando correspondía" : "")));
        return true;
    }

    @Transactional
    public boolean eliminar(Long id) {
        Reserva reserva = reservaRepository.findByIdConBloqueo(id).orElse(null);
        if (reserva == null) return false;
        if (pagoRepository.existsByReserva_Id(id) || resenaRepository.existsByReserva_Id(id)) return false;
        if ("Pendiente".equalsIgnoreCase(reserva.getEstado()) && reserva.isInventarioDescontado()) {
            Producto producto = productoRepository.findByIdConBloqueo(reserva.getProductoRef().getId())
                    .orElseThrow(() -> new IllegalStateException("No se pudo recuperar el producto de la reserva."));
            producto.setStock(producto.getStock() + reserva.getCantidad());
        }
        historialRepository.deleteByReserva_Id(id);
        reservaRepository.delete(reserva);
        return true;
    }

    public long contarPorEstado(String estado) { return reservaRepository.countByEstadoIgnoreCase(estado); }
    public int contar() { return Math.toIntExact(reservaRepository.count()); }

    private String normalizarEstado(String estado) {
        String valor = estado.trim();
        if ("Pendiente".equalsIgnoreCase(valor)) return "Pendiente";
        if ("Completada".equalsIgnoreCase(valor)) return "Completada";
        if ("Cancelada".equalsIgnoreCase(valor)) return "Cancelada";
        throw new IllegalArgumentException("El estado de la reserva no es válido.");
    }

    private double redondear(double importe) {
        return Math.round(importe * 100.0d) / 100.0d;
    }
}
