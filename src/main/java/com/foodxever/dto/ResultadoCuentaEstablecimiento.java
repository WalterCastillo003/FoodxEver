package com.foodxever.dto;

import com.foodxever.model.Establecimiento;

/** Resultado del alta de un establecimiento y la provisión de su cuenta de acceso. */
public record ResultadoCuentaEstablecimiento(
        Establecimiento establecimiento,
        boolean correoEnviado,
        boolean cuentaCreada,
        boolean envioPrueba
) {
}
