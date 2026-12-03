package com.foodxever.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class CuentaEstablecimientoMailService {
    private final ResendEmailService resendEmailService;

    @Value("${foodxever.app.base-url:http://localhost:8080}")
    private String baseUrl;

    public CuentaEstablecimientoMailService(ResendEmailService resendEmailService) {
        this.resendEmailService = resendEmailService;
    }

    /** Envía un enlace de activación de un solo uso, válido durante 24 horas. */
    public boolean enviarActivacion(String destinatario, String nombreResponsable,
                                    String nombreEstablecimiento, String token) {
        if (baseUrl == null || baseUrl.isBlank()) {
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

        return resendEmailService.enviar(destinatario,
                "FoodxEver: activa el acceso de tu establecimiento", cuerpo,
                "activacion-establecimiento:" + destinatario);
    }

    public boolean isModoPrueba() {
        return resendEmailService.isTestMode();
    }

    public String getDestinatarioPrueba() {
        return resendEmailService.getTestRecipient();
    }
}
