package com.foodxever.dto;

public record ProductoApiDTO(Long id, String nombre, String categoria, String establecimiento,
                             double precio, double precioOriginal, int stock, boolean activo) {
}
