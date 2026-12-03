package com.foodxever.service;

import com.foodxever.dto.TipoCambioDTO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

import java.time.Duration;
import java.time.Instant;

@Service
public class TipoCambioService {
    private final RestClient restClient = RestClient.create();

    @Value("${foodxever.api.tipo-cambio.url:https://api.endpoint.pe/v1/tipo-cambio}")
    private String apiUrl;

    @Value("${foodxever.api.tipo-cambio.token:}")
    private String apiToken;

    private TipoCambioDTO cache;
    private Instant consultadoEn;

    /* SUNAT publica un valor diario. La caché de 24 h reduce el consumo de créditos. */
    private static final Duration CACHE_TTL = Duration.ofHours(24);

    public synchronized TipoCambioDTO consultar() {
        if (apiToken == null || apiToken.isBlank()) {
            throw new IllegalStateException(
                    "El servicio de tipo de cambio todavía no está configurado. El administrador debe definir FOODXEVER_API_TOKEN.");
        }

        if (cache != null && consultadoEn != null
                && Duration.between(consultadoEn, Instant.now()).compareTo(CACHE_TTL) < 0) {
            return cache;
        }

        try {
            JsonNode respuesta = restClient.get()
                    .uri(apiUrl)
                    .header("Authorization", "Bearer " + apiToken.trim())
                    .retrieve()
                    .body(JsonNode.class);

            JsonNode data = respuesta == null ? null : respuesta.path("data");
            if (respuesta == null || !respuesta.path("success").asBoolean(false) || data == null
                    || !data.path("compra").isNumber() || !data.path("venta").isNumber()) {
                throw new IllegalStateException(
                        "La API de tipo de cambio respondió, pero no entregó valores válidos de compra y venta.");
            }

            double compra = data.path("compra").asDouble();
            double venta = data.path("venta").asDouble();
            if (compra <= 0 || venta <= 0) {
                throw new IllegalStateException("La API devolvió un tipo de cambio fuera del rango esperado.");
            }

            cache = new TipoCambioDTO(
                    data.path("fecha").asText(""),
                    data.path("moneda").asText("USD"),
                    compra,
                    venta,
                    data.path("fuente").asText("SUNAT"));
            consultadoEn = Instant.now();
            return cache;
        } catch (RestClientResponseException ex) {
            int status = ex.getStatusCode().value();
            String mensaje = switch (status) {
                case 401 -> "El token de endpoint.pe no es válido. Revisa FOODXEVER_API_TOKEN o genera una clave nueva.";
                case 402 -> "El proveedor rechazó la consulta por el estado de créditos o del plan. Revisa tu panel de endpoint.pe.";
                case 403 -> "La clave API está desactivada o revocada. Activa una clave en endpoint.pe y actualiza FOODXEVER_API_TOKEN.";
                case 502 -> "El proveedor no pudo obtener el dato de SUNAT en este momento. Inténtalo más tarde.";
                default -> "El servicio de tipo de cambio respondió con un error HTTP " + status + ". Inténtalo más tarde.";
            };
            throw new IllegalStateException(mensaje, ex);
        } catch (RestClientException ex) {
            throw new IllegalStateException(
                    "No fue posible conectar con el servicio de tipo de cambio. Comprueba tu conexión e inténtalo más tarde.", ex);
        }
    }
}
