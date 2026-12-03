package com.foodxever.service;

import com.foodxever.dto.ResultadoCuentaEstablecimiento;
import com.foodxever.model.Establecimiento;
import com.foodxever.model.Rol;
import com.foodxever.model.Usuario;
import com.foodxever.repository.EstablecimientoRepository;
import com.foodxever.repository.RolRepository;
import com.foodxever.repository.UsuarioRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Optional;

@Service
public class CuentaEstablecimientoService {
    private static final int HORAS_VIGENCIA_TOKEN = 24;
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final EstablecimientoRepository establecimientoRepository;
    private final UsuarioRepository usuarioRepository;
    private final RolRepository rolRepository;
    private final PasswordEncoder passwordEncoder;
    private final CuentaEstablecimientoMailService mailService;

    public CuentaEstablecimientoService(EstablecimientoRepository establecimientoRepository,
                                        UsuarioRepository usuarioRepository,
                                        RolRepository rolRepository,
                                        PasswordEncoder passwordEncoder,
                                        CuentaEstablecimientoMailService mailService) {
        this.establecimientoRepository = establecimientoRepository;
        this.usuarioRepository = usuarioRepository;
        this.rolRepository = rolRepository;
        this.passwordEncoder = passwordEncoder;
        this.mailService = mailService;
    }

    /** Crea el negocio y su cuenta de responsable dentro de una única transacción. */
    @Transactional
    public ResultadoCuentaEstablecimiento crearEstablecimientoConCuenta(Establecimiento establecimiento) {
        validarEstablecimiento(establecimiento);
        String correo = normalizarCorreo(establecimiento.getCorreo());
        if (usuarioRepository.existsByCorreoIgnoreCase(correo)) {
            throw new IllegalArgumentException("Ese correo ya pertenece a una cuenta de FoodxEver. Utiliza otro correo o vincula la cuenta existente desde Usuarios y roles.");
        }

        establecimiento.setCorreo(correo);
        establecimiento.setActivo(true);
        establecimiento.setPropietarioRef(null);
        Establecimiento guardado = establecimientoRepository.save(establecimiento);

        Usuario responsable = crearUsuarioResponsable(
                nombreResponsable(establecimiento), correo, guardado.getNombre());
        String token = generarToken();
        prepararActivacion(responsable, token);
        responsable = usuarioRepository.save(responsable);

        guardado.setPropietarioRef(responsable);
        establecimientoRepository.save(guardado);

        boolean correoEnviado = mailService.enviarActivacion(
                responsable.getCorreo(), responsable.getNombre(), guardado.getNombre(), token);
        return new ResultadoCuentaEstablecimiento(guardado, correoEnviado, true, mailService.isModoPrueba());
    }

    /** Crea o reenvía el enlace de activación de un negocio que ya estaba registrado. */
    @Transactional
    public ResultadoCuentaEstablecimiento crearOReenviarCuenta(Long establecimientoId) {
        Establecimiento establecimiento = establecimientoRepository.findById(establecimientoId)
                .orElseThrow(() -> new IllegalArgumentException("No se encontró el establecimiento."));

        Usuario responsable = establecimiento.getPropietarioRef();
        boolean cuentaCreada = false;
        if (responsable != null) {
            if (!"ESTABLECIMIENTO".equalsIgnoreCase(responsable.getRol())) {
                throw new IllegalArgumentException("La cuenta vinculada no tiene el rol ESTABLECIMIENTO. Revisa su asignación en Usuarios y roles.");
            }
            if (responsable.isHabilitado()) {
                throw new IllegalArgumentException("Este establecimiento ya tiene una cuenta activa.");
            }
        } else {
            validarCorreo(establecimiento.getCorreo());
            String correo = normalizarCorreo(establecimiento.getCorreo());
            if (usuarioRepository.existsByCorreoIgnoreCase(correo)) {
                throw new IllegalArgumentException("El correo del establecimiento ya pertenece a otra cuenta. Desde Usuarios y roles, crea o vincula la cuenta responsable manualmente.");
            }
            responsable = crearUsuarioResponsable(establecimiento.getNombre(), correo, establecimiento.getNombre());
            establecimiento.setPropietarioRef(responsable);
            cuentaCreada = true;
        }

        String token = generarToken();
        prepararActivacion(responsable, token);
        usuarioRepository.save(responsable);
        establecimientoRepository.save(establecimiento);
        boolean correoEnviado = mailService.enviarActivacion(
                responsable.getCorreo(), responsable.getNombre(), establecimiento.getNombre(), token);
        return new ResultadoCuentaEstablecimiento(establecimiento, correoEnviado, cuentaCreada, mailService.isModoPrueba());
    }

    @Transactional(readOnly = true)
    public boolean tokenValido(String token) {
        if (token == null || token.isBlank() || token.length() > 100) return false;
        Optional<Usuario> resultado = usuarioRepository.findByTokenActivacionHash(hashToken(token));
        if (resultado.isEmpty()) return false;
        Usuario usuario = resultado.get();
        return !usuario.isHabilitado()
                && usuario.getTokenActivacionExpira() != null
                && usuario.getTokenActivacionExpira().isAfter(LocalDateTime.now(ZoneOffset.UTC));
    }

    @Transactional
    public void activarCuenta(String token, String nuevaContrasena) {
        if (nuevaContrasena == null || nuevaContrasena.length() < 8 || nuevaContrasena.length() > 72) {
            throw new IllegalArgumentException("La contraseña debe tener entre 8 y 72 caracteres.");
        }
        if (token == null || token.isBlank() || token.length() > 100) {
            throw new IllegalArgumentException("El enlace de activación no es válido.");
        }
        Usuario usuario = usuarioRepository.findByTokenActivacionHash(hashToken(token))
                .orElseThrow(() -> new IllegalArgumentException("El enlace de activación no es válido o ya fue utilizado."));
        if (usuario.isHabilitado() || usuario.getTokenActivacionExpira() == null
                || !usuario.getTokenActivacionExpira().isAfter(LocalDateTime.now(ZoneOffset.UTC))) {
            throw new IllegalArgumentException("El enlace de activación ha vencido o ya fue utilizado. Solicita uno nuevo al administrador.");
        }
        usuario.setContrasena(passwordEncoder.encode(nuevaContrasena));
        usuario.setHabilitado(true);
        usuario.setTokenActivacionHash(null);
        usuario.setTokenActivacionExpira(null);
        usuarioRepository.save(usuario);
    }

    private Usuario crearUsuarioResponsable(String nombre, String correo, String nombreEstablecimiento) {
        Rol rol = rolRepository.findByNombreIgnoreCase("ESTABLECIMIENTO")
                .orElseThrow(() -> new IllegalStateException("No existe el rol ESTABLECIMIENTO en la base de datos."));
        Usuario usuario = new Usuario();
        usuario.setNombre(nombre);
        usuario.setCorreo(correo);
        // Contraseña aleatoria de alta entropía: nunca se entrega ni se envía por correo.
        usuario.setContrasena(passwordEncoder.encode(generarToken()));
        usuario.setRolRef(rol);
        usuario.setNombreEstablecimiento(nombreEstablecimiento);
        usuario.setHabilitado(false);
        return usuario;
    }

    private void prepararActivacion(Usuario usuario, String token) {
        usuario.setTokenActivacionHash(hashToken(token));
        usuario.setTokenActivacionExpira(LocalDateTime.now(ZoneOffset.UTC).plusHours(HORAS_VIGENCIA_TOKEN));
        usuario.setHabilitado(false);
    }

    private void validarEstablecimiento(Establecimiento establecimiento) {
        if (establecimiento.getNombre() == null || establecimiento.getNombre().isBlank()
                || establecimiento.getNombre().trim().length() > 120) {
            throw new IllegalArgumentException("El nombre del establecimiento es obligatorio y no puede superar 120 caracteres.");
        }
        if (establecimiento.getDireccion() == null || establecimiento.getDireccion().isBlank()
                || establecimiento.getDireccion().trim().length() > 180) {
            throw new IllegalArgumentException("La dirección es obligatoria y no puede superar 180 caracteres.");
        }
        if (establecimiento.getCategoria() == null || establecimiento.getCategoria().isBlank()
                || establecimiento.getCategoria().trim().length() > 70) {
            throw new IllegalArgumentException("Selecciona una categoría válida.");
        }
        validarCorreo(establecimiento.getCorreo());
        establecimiento.setNombre(establecimiento.getNombre().trim());
        establecimiento.setDireccion(establecimiento.getDireccion().trim());
        establecimiento.setCategoria(establecimiento.getCategoria().trim());
        establecimiento.setTelefono(establecimiento.getTelefono() == null ? null : establecimiento.getTelefono().trim());
        establecimiento.setNombreResponsable(nombreResponsable(establecimiento));
    }

    private String nombreResponsable(Establecimiento establecimiento) {
        String nombre = establecimiento.getNombreResponsable();
        return nombre == null || nombre.isBlank()
                ? establecimiento.getNombre().trim()
                : nombre.trim().substring(0, Math.min(nombre.trim().length(), 100));
    }

    private void validarCorreo(String correo) {
        if (correo == null || correo.isBlank() || correo.trim().length() > 160
                || !correo.trim().matches("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")) {
            throw new IllegalArgumentException("Introduce un correo electrónico válido de hasta 160 caracteres.");
        }
    }

    private String normalizarCorreo(String correo) {
        return correo.trim().toLowerCase(Locale.ROOT);
    }

    private String generarToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("No se pudo preparar el token de activación.", ex);
        }
    }
}
