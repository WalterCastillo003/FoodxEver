package com.foodxever.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
public class CuentaEstablecimientoMailService {
    private static final Logger log = LoggerFactory.getLogger(CuentaEstablecimientoMailService.class);

    private final JavaMailSender mailSender;

    @Value("${foodxever.mail.enabled:false}")
    private boolean enabled;

    @Value("${foodxever.mail.from:}")
    private String from;

    @Value("${foodxever.app.base-url:http://localhost:8080}")
    private String baseUrl;

    public CuentaEstablecimientoMailService(JavaMailSender mailSender) {
        this.mailSender = mailSender;
    }

    /** Envía un enlace de activación de un solo uso, válido durante 24 horas. */
    public boolean enviarActivacion(String destinatario, String nombreResponsable,
                                    String nombreEstablecimiento, String token) {
        if (!enabled) {
            log.warn("No se envió la activación de {}: MAIL_ENABLED no está activo.", destinatario);
            return false;
        }
        if (from == null || from.isBlank()) {
            log.warn("No se envió la activación de {}: MAIL_FROM/MAIL_USERNAME no está configurado.", destinatario);
            return false;
        }
        if (baseUrl == null || baseUrl.isBlank()) {
            log.warn("No se envió la activación de {}: FOODXEVER_BASE_URL no está configurado.", destinatario);
            return false;
        }

        String urlBase = baseUrl.trim().replaceAll("/+$", "");
        String enlace = urlBase + "/activar-cuenta?token=" + token;
        String cuerpo = "Hola " + nombreResponsable + ",\n\n"
                + "Se ha creado una cuenta para administrar el establecimiento " + nombreEstablecimiento
                + " en FoodxEver.\n\n"
                + "Para activar tu cuenta y establecer tu propia contraseña, abre este enlace:\n"
                + enlace + "\n\n"
                + "El enlace es de un solo uso y vence en 24 horas. Si no esperabas este mensaje, puedes ignorarlo.\n\n"
                + "FoodxEver";

        try {
            SimpleMailMessage message = new SimpleMailMessage();
            message.setFrom(from);
            message.setTo(destinatario);
            message.setSubject("FoodxEver: activa el acceso de tu establecimiento");
            message.setText(cuerpo);
            mailSender.send(message);
            log.info("Se envió el enlace de activación de establecimiento a {}.", destinatario);
            return true;
        } catch (MailException ex) {
            log.warn("No se pudo enviar el enlace de activación a {}: {}", destinatario, ex.getMessage());
            return false;
        }
    }
}
