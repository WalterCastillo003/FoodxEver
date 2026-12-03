package com.foodxever.service;

import com.foodxever.model.Reserva;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class ReservaMailService {
    private static final Logger log = LoggerFactory.getLogger(ReservaMailService.class);

    private final ResendEmailService resendEmailService;

    @Value("${foodxever.mail.admin:}")
    private String adminEmail;

    public ReservaMailService(ResendEmailService resendEmailService) {
        this.resendEmailService = resendEmailService;
    }

    /** La reserva ya está guardada; un error de correo nunca deshace la reserva. */
    public void notificarReserva(Reserva reserva) {
        if (!resendEmailService.isEnabled()) {
            log.info("Notificaciones desactivadas; reserva #{} guardada sin enviar correo.", reserva.getId());
            return;
        }

        String producto = reserva.getProductoNombre();
        String cuerpo = "Tu reserva en FoodxEver fue registrada correctamente.\n\n"
                + "Número: #" + reserva.getId() + "\n"
                + "Producto: " + producto + "\n"
                + "Cantidad: " + reserva.getCantidad() + "\n"
                + "Total: S/ " + String.format(java.util.Locale.ROOT, "%.2f", reserva.getTotal()) + "\n"
                + "Estado: " + reserva.getEstado() + "\n\n"
                + "Esta confirmación acredita el registro de la reserva; no representa un cobro o pago realizado.\n"
                + "Gracias por usar FoodxEver.";

        if (reserva.getUsuarioRef() != null && reserva.getUsuarioRef().getCorreo() != null
                && !reserva.getUsuarioRef().getCorreo().isBlank()) {
            enviarSeguro(reserva.getUsuarioRef().getCorreo(),
                    "FoodxEver: reserva #" + reserva.getId() + " registrada", cuerpo, reserva.getId(), "consumidor");
        }
        if (adminEmail != null && !adminEmail.isBlank()) {
            String aviso = "Se registró una nueva reserva en FoodxEver.\n\n"
                    + "Número: #" + reserva.getId() + "\n"
                    + "Cliente: " + reserva.getCliente() + "\n"
                    + "Producto: " + producto + "\n"
                    + "Cantidad: " + reserva.getCantidad() + "\n"
                    + "Total: S/ " + String.format(java.util.Locale.ROOT, "%.2f", reserva.getTotal()) + "\n"
                    + "Estado: " + reserva.getEstado();
            enviarSeguro(adminEmail, "FoodxEver: nueva reserva #" + reserva.getId(),
                    aviso, reserva.getId(), "administrador");
        }
    }

    private void enviarSeguro(String destinatario, String asunto, String cuerpo, Long reservaId, String tipo) {
        boolean enviado = resendEmailService.enviar(destinatario, asunto, cuerpo,
                "reserva:" + reservaId + ":" + tipo);
        if (!enviado) {
            log.warn("La reserva #{} se guardó, pero Resend no aceptó el correo de tipo {}.", reservaId, tipo);
        }
    }
}
