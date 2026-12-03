package com.foodxever.controller;

import com.foodxever.service.TipoCambioService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class TipoCambioController {
    private final TipoCambioService tipoCambioService;

    public TipoCambioController(TipoCambioService tipoCambioService) {
        this.tipoCambioService = tipoCambioService;
    }

    @GetMapping("/tipo-cambio")
    public String pagina(Model model) {
        try {
            model.addAttribute("tipoCambio", tipoCambioService.consultar());
        } catch (IllegalStateException ex) {
            model.addAttribute("error", ex.getMessage());
        }
        return "tipo-cambio";
    }
}
