package com.foodxever.service;

import com.foodxever.model.Reserva;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class ReservaMailService {
    private static final Logger log = LoggerFactory.getLogger(ReservaMailService.class);

    private final JavaMailSender mailSender;
    @Value("${foodxever.mail.enabled:false}")
    private boolean enabled;
    @Value("${foodxever.mail.from:}")
    private String from;
    @Value("${foodxever.mail.admin:}")
    private String adminEmail;

    public ReservaMailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    /** Se ejecuta después de guardar la reserva; un fallo SMTP nunca deshace la reserva. */
    public void notificarReserva(Reserva reserva) {
        if (!enabled) {
            log.info("Notificaciones por correo desactivadas; reserva #{} guardada sin enviar email.", reserva.getId());
            return;
        }
        if (from == null || from.isBlank()) {
            log.warn("No se envió el correo de la reserva #{}: MAIL_FROM no está configurado.", reserva.getId());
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
                    "FoodxEver: reserva #" + reserva.getId() + " registrada", cuerpo, reserva.getId());
        }
        if (adminEmail != null && !adminEmail.isBlank()) {
            String aviso = "Se registró una nueva reserva en FoodxEver.\n\n"
                    + "Número: #" + reserva.getId() + "\n"
                    + "Cliente: " + reserva.getCliente() + "\n"
                    + "Producto: " + producto + "\n"
                    + "Cantidad: " + reserva.getCantidad() + "\n"
                    + "Total: S/ " + String.format(java.util.Locale.ROOT, "%.2f", reserva.getTotal()) + "\n"
                    + "Estado: " + reserva.getEstado();
            enviarSeguro(adminEmail, "FoodxEver: nueva reserva #" + reserva.getId(), aviso, reserva.getId());
        }
    }

    private void enviarSeguro(String destinatario, String asunto, String cuerpo, Long reservaId) {
        try {
            enviar(destinatario, asunto, cuerpo);
        } catch (MailException ex) {
            log.warn("La reserva #{} se guardó, pero no se pudo enviar un correo a {}: {}",
                    reservaId, destinatario, ex.getMessage());
        }
    }

    private void enviar(String destinatario, String asunto, String cuerpo) {
        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(from);
        message.setTo(destinatario);
        message.setSubject(asunto);
        message.setText(cuerpo);
        mailSender.send(message);
    }
}
