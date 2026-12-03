package com.foodxever.controller;

import com.foodxever.service.TipoCambioService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api")
public class TipoCambioApiController {
    private final TipoCambioService tipoCambioService;

    public TipoCambioApiController(TipoCambioService tipoCambioService) {
        this.tipoCambioService = tipoCambioService;
    }

    @GetMapping("/tipo-cambio")
    public ResponseEntity<?> consultar() {
        try {
            return ResponseEntity.ok(tipoCambioService.consultar());
        } catch (IllegalStateException ex) {
            return ResponseEntity.status(503).body(Map.of("error", ex.getMessage()));
        }
    }
}
