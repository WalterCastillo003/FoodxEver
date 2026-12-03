package com.foodxever.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Envía correo transaccional mediante la API HTTPS de Resend. */
@Service
public class ResendEmailService {
    private static final Logger log = LoggerFactory.getLogger(ResendEmailService.class);
    private static final URI RESEND_EMAILS_URI = URI.create("https://api.resend.com/emails");
    private static final Pattern ID_PATTERN = Pattern.compile("\\\"id\\\"\\s*:\\s*\\\"([^\\\"]+)\\\"");

    private final HttpClient httpClient;

    @Value("${foodxever.mail.enabled:false}")
    private boolean enabled;

    @Value("${foodxever.mail.resend.api-key:}")
    private String apiKey;

    @Value("${foodxever.mail.resend.from:FoodxEver <onboarding@resend.dev>}")
    private String from;

    @Value("${foodxever.mail.resend.test-mode:true}")
    private boolean testMode;

    @Value("${foodxever.mail.resend.test-recipient:}")
    private String testRecipient;

    public ResendEmailService() {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    /**
     * En modo de prueba, redirige todo a la dirección propietaria de Resend y
     * agrega el destinatario real previsto al asunto y al cuerpo. Resend limita
     * onboarding@resend.dev al correo de la cuenta Resend.
     */
    public boolean enviar(String destinatarioReal, String asunto, String cuerpo, String referencia) {
        if (!enabled) {
            log.info("Correo desactivado. No se envió el mensaje de referencia {}.", referencia);
            return false;
        }
        if (apiKey == null || apiKey.isBlank()) {
            log.warn("Resend no está configurado: falta RESEND_API_KEY. Referencia: {}.", referencia);
            return false;
        }
        if (from == null || from.isBlank()) {
            log.warn("Resend no está configurado: falta RESEND_FROM. Referencia: {}.", referencia);
            return false;
        }
        if (destinatarioReal == null || destinatarioReal.isBlank()) {
            log.warn("No se envió correo: el destinatario está vacío. Referencia: {}.", referencia);
            return false;
        }

        String destinatarioEfectivo = destinatarioReal.trim();
        String asuntoFinal = asunto;
        String cuerpoFinal = cuerpo;
        if (testMode) {
            if (testRecipient == null || testRecipient.isBlank()) {
                log.warn("Resend está en modo de prueba, pero falta RESEND_TEST_RECIPIENT. Referencia: {}.", referencia);
                return false;
            }
            destinatarioEfectivo = testRecipient.trim();
            asuntoFinal = "[PRUEBA FOODXEVER - destinatario previsto: " + destinatarioReal.trim() + "] " + asunto;
            cuerpoFinal = "MODO DE PRUEBA DE FOODXEVER\n"
                    + "Este mensaje se redirigió al buzón configurado en RESEND_TEST_RECIPIENT.\n"
                    + "Destinatario real previsto: " + destinatarioReal.trim() + "\n"
                    + "No se entregó al destinatario real mientras el modo de prueba esté activo.\n\n"
                    + cuerpo;
        }

        String payload = "{" +
                "\"from\":" + jsonString(from.trim()) + "," +
                "\"to\":[" + jsonString(destinatarioEfectivo) + "]," +
                "\"subject\":" + jsonString(asuntoFinal) + "," +
                "\"text\":" + jsonString(cuerpoFinal) +
                "}";

        try {
            HttpRequest request = HttpRequest.newBuilder(RESEND_EMAILS_URI)
                    .timeout(Duration.ofSeconds(20))
                    .header("Authorization", "Bearer " + apiKey.trim())
                    .header("Content-Type", "application/json; charset=UTF-8")
                    .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                    .build();
            HttpResponse<String> response = httpClient.send(request,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (response.statusCode() >= 200 && response.statusCode() < 300) {
                String emailId = extraerId(response.body());
                log.info("Resend aceptó el correo de referencia {}. id={}, modoPrueba={}, destinatarioEfectivo={}",
                        referencia, emailId, testMode, destinatarioEfectivo);
                return true;
            }
            log.warn("Resend rechazó el correo de referencia {}. HTTP {}. Respuesta: {}",
                    referencia, response.statusCode(), limitar(response.body(), 700));
            return false;
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.warn("Se interrumpió la solicitud a Resend para la referencia {}.", referencia);
            return false;
        } catch (IOException | IllegalArgumentException ex) {
            log.warn("No se pudo conectar con Resend para la referencia {}: {}", referencia, ex.getMessage());
            return false;
        }
    }

    public boolean isEnabled() {
        return enabled;
    }

    public boolean isTestMode() {
        return testMode;
    }

    public String getTestRecipient() {
        return testRecipient == null ? "" : testRecipient.trim();
    }

    private String extraerId(String responseBody) {
        if (responseBody == null) return "no-disponible";
        Matcher matcher = ID_PATTERN.matcher(responseBody);
        return matcher.find() ? matcher.group(1) : "no-disponible";
    }

    private String limitar(String value, int max) {
        if (value == null) return "sin cuerpo";
        String limpio = value.replaceAll("[\\r\\n\\t]+", " ").trim();
        return limpio.length() <= max ? limpio : limpio.substring(0, max) + "…";
    }

    private String jsonString(String value) {
        StringBuilder out = new StringBuilder(value.length() + 2).append('"');
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\b' -> out.append("\\b");
                case '\f' -> out.append("\\f");
                case '\n' -> out.append("\\n");
                case '\r' -> out.append("\\r");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
                }
            }
        }
        return out.append('"').toString();
    }
}
