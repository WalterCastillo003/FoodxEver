package com.foodxever.service;

import com.foodxever.dto.UsuarioAdminForm;
import com.foodxever.model.Rol;
import com.foodxever.model.Usuario;
import com.foodxever.repository.EstablecimientoRepository;
import com.foodxever.repository.ResenaRepository;
import com.foodxever.repository.ReservaRepository;
import com.foodxever.repository.RolRepository;
import com.foodxever.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

@Service
public class UsuarioService {
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final ReservaRepository reservaRepository;
    private final ResenaRepository resenaRepository;
    private final EstablecimientoRepository establecimientoRepository;

    public UsuarioService(UsuarioRepository usuarioRepository, RolRepository rolRepository,
                          PasswordEncoder passwordEncoder, ReservaRepository reservaRepository,
                          ResenaRepository resenaRepository, EstablecimientoRepository establecimientoRepository) {
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
        this.reservaRepository = reservaRepository;
        this.resenaRepository = resenaRepository;
        this.establecimientoRepository = establecimientoRepository;
    }

    public List<Usuario> listar() {
        return usuarioRepository.findAllByOrderByNombreAsc();
    }

    @Transactional
    public Usuario agregar(Usuario usuario) {
        // Método reservado al registro público: nunca permite elegir ADMIN ni ESTABLECIMIENTO.
        if (usuario.getNombre() == null || usuario.getNombre().isBlank()
                || usuario.getNombre().trim().length() > 100) {
            throw new IllegalArgumentException("El nombre es obligatorio y no puede superar 100 caracteres.");
        }
        if (usuario.getCorreo() == null || usuario.getCorreo().isBlank()
                || usuario.getCorreo().trim().length() > 160
                || !usuario.getCorreo().trim().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Introduce un correo electrónico válido de hasta 160 caracteres.");
        }
        if (usuarioRepository.existsByCorreoIgnoreCase(usuario.getCorreo().trim())) {
            throw new IllegalArgumentException("El correo ya está registrado.");
        }
        if (usuario.getContrasena() == null || usuario.getContrasena().length() < 8
                || usuario.getContrasena().length() > 72) {
            throw new IllegalArgumentException("La contraseña debe tener entre 8 y 72 caracteres.");
        }
        Rol consumidor = rolRepository.findByNombreIgnoreCase("CONSUMIDOR")
                .orElseThrow(() -> new IllegalStateException("No se encontró el rol CONSUMIDOR."));
        usuario.setRolRef(consumidor);
        usuario.setNombre(usuario.getNombre().trim());
        usuario.setCorreo(usuario.getCorreo().trim().toLowerCase(Locale.ROOT));
        usuario.setNombreEstablecimiento(null);
        usuario.setContrasena(passwordEncoder.encode(usuario.getContrasena()));
        return usuarioRepository.save(usuario);
    }

    public Optional<Usuario> buscarPorId(Long id) {
        return usuarioRepository.findById(id);
    }

    public Optional<Usuario> buscarPorCorreo(String correo) {
        if (correo == null || correo.isBlank()) return Optional.empty();
        return usuarioRepository.findByCorreoIgnoreCase(correo.trim());
    }

    public boolean existeCorreo(String correo) {
        return correo != null && usuarioRepository.existsByCorreoIgnoreCase(correo.trim());
    }

    public Optional<Usuario> autenticar(String correo, String contrasena) {
        if (correo == null || contrasena == null) return Optional.empty();
        return usuarioRepository.findByCorreoIgnoreCase(correo.trim())
                .filter(usuario -> passwordEncoder.matches(contrasena, usuario.getContrasena()));
    }

    @Transactional
    public Usuario crearDesdeAdministracion(UsuarioAdminForm form) {
        validarDatosAdministrativos(form, null, true);
        Usuario usuario = new Usuario();
        aplicarDatosAdministrativos(usuario, form, true);
        Usuario guardado = usuarioRepository.save(usuario);
        vincularEstablecimiento(guardado, form);
        return usuarioRepository.save(guardado);
    }

    @Transactional
    public Usuario actualizarDesdeAdministracion(Long id, UsuarioAdminForm form) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("No se encontró el usuario."));
        validarDatosAdministrativos(form, id, false);
        aplicarDatosAdministrativos(usuario, form, false);
        Usuario guardado = usuarioRepository.save(usuario);
        vincularEstablecimiento(guardado, form);
        return usuarioRepository.save(guardado);
    }

    @Transactional
    public void eliminarDesdeAdministracion(Long id) {
        Usuario usuario = usuarioRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("No se encontró el usuario."));
        if (reservaRepository.existsByUsuarioRef_Id(id)
                || resenaRepository.existsByUsuario_Id(id)
                || establecimientoRepository.existsByPropietarioRef_Id(id)) {
            throw new IllegalArgumentException("No se puede eliminar este usuario porque tiene reservas, reseñas o establecimientos asociados.");
        }
        if ("ADMIN".equalsIgnoreCase(usuario.getRol())
                && usuarioRepository.countByRolRef_NombreIgnoreCase("ADMIN") <= 1) {
            throw new IllegalArgumentException("No puedes eliminar el último administrador de FoodxEver.");
        }
        usuarioRepository.delete(usuario);
    }

    private void validarDatosAdministrativos(UsuarioAdminForm form, Long idActual, boolean esNuevo) {
        if (form.getNombre() == null || form.getNombre().isBlank()) {
            throw new IllegalArgumentException("El nombre del usuario es obligatorio.");
        }
        if (form.getNombre().trim().length() > 100) {
            throw new IllegalArgumentException("El nombre no puede superar 100 caracteres.");
        }
        if (form.getCorreo() == null || !form.getCorreo().trim().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Introduce un correo electrónico válido.");
        }
        if (form.getCorreo().trim().length() > 160) {
            throw new IllegalArgumentException("El correo no puede superar 160 caracteres.");
        }
        if (form.getNombreEstablecimiento() != null && form.getNombreEstablecimiento().trim().length() > 120) {
            throw new IllegalArgumentException("El nombre del establecimiento no puede superar 120 caracteres.");
        }
        String correo = form.getCorreo().trim().toLowerCase(Locale.ROOT);
        boolean correoDuplicado = idActual == null
                ? usuarioRepository.existsByCorreoIgnoreCase(correo)
                : usuarioRepository.existsByCorreoIgnoreCaseAndIdNot(correo, idActual);
        if (correoDuplicado) throw new IllegalArgumentException("Ya existe un usuario con ese correo.");
        if (form.getRolId() == null || !rolRepository.existsById(form.getRolId())) {
            throw new IllegalArgumentException("Selecciona un rol válido.");
        }
        String clave = form.getContrasena();
        if (esNuevo && (clave == null || clave.length() < 8 || clave.length() > 72)) {
            throw new IllegalArgumentException("La contraseña debe tener entre 8 y 72 caracteres.");
        }
        if (!esNuevo && clave != null && !clave.isBlank() && (clave.length() < 8 || clave.length() > 72)) {
            throw new IllegalArgumentException("La nueva contraseña debe tener entre 8 y 72 caracteres.");
        }
        Rol rolSeleccionado = rolRepository.findById(form.getRolId())
                .orElseThrow(() -> new IllegalArgumentException("Selecciona un rol válido."));
        if ("ESTABLECIMIENTO".equalsIgnoreCase(rolSeleccionado.getNombre())) {
            if (form.getNombreEstablecimiento() == null || form.getNombreEstablecimiento().isBlank()) {
                throw new IllegalArgumentException("Selecciona el establecimiento que administrará esta cuenta.");
            }
            com.foodxever.model.Establecimiento establecimiento = establecimientoRepository
                    .findByNombreIgnoreCase(form.getNombreEstablecimiento().trim())
                    .orElseThrow(() -> new IllegalArgumentException("No existe el establecimiento seleccionado."));
            if (establecimiento.getPropietarioRef() != null
                    && !establecimiento.getPropietarioRef().getId().equals(idActual)) {
                throw new IllegalArgumentException("Ese establecimiento ya tiene una cuenta responsable asignada.");
            }
        }
    }

    private void aplicarDatosAdministrativos(Usuario usuario, UsuarioAdminForm form, boolean esNuevo) {
        Rol rol = rolRepository.findById(form.getRolId())
                .orElseThrow(() -> new IllegalArgumentException("Selecciona un rol válido."));
        usuario.setNombre(form.getNombre().trim());
        usuario.setCorreo(form.getCorreo().trim().toLowerCase(Locale.ROOT));
        usuario.setRolRef(rol);
        usuario.setNombreEstablecimiento("ESTABLECIMIENTO".equalsIgnoreCase(rol.getNombre())
                ? limpiar(form.getNombreEstablecimiento()) : null);
        if (esNuevo || (form.getContrasena() != null && !form.getContrasena().isBlank())) {
            usuario.setContrasena(passwordEncoder.encode(form.getContrasena()));
        }
    }

    @Transactional
    private void vincularEstablecimiento(Usuario usuario, UsuarioAdminForm form) {
        com.foodxever.model.Establecimiento anterior = usuario.getId() == null ? null
                : establecimientoRepository.findFirstByPropietarioRef_Id(usuario.getId()).orElse(null);
        boolean esEstablecimiento = "ESTABLECIMIENTO".equalsIgnoreCase(usuario.getRol());
        com.foodxever.model.Establecimiento nuevo = null;
        if (esEstablecimiento) {
            nuevo = establecimientoRepository.findByNombreIgnoreCase(form.getNombreEstablecimiento().trim())
                    .orElseThrow(() -> new IllegalArgumentException("No existe el establecimiento seleccionado."));
            if (nuevo.getPropietarioRef() != null
                    && !nuevo.getPropietarioRef().getId().equals(usuario.getId())) {
                throw new IllegalArgumentException("Ese establecimiento ya tiene una cuenta responsable asignada.");
            }
        }
        if (anterior != null && (nuevo == null || !anterior.getId().equals(nuevo.getId()))) {
            anterior.setPropietarioRef(null);
            establecimientoRepository.save(anterior);
        }
        if (nuevo != null) {
            nuevo.setPropietarioRef(usuario);
            establecimientoRepository.save(nuevo);
            usuario.setNombreEstablecimiento(nuevo.getNombre());
        } else {
            usuario.setNombreEstablecimiento(null);
        }
    }

    private String limpiar(String valor) {
        return valor == null || valor.isBlank() ? null : valor.trim();
    }
}
