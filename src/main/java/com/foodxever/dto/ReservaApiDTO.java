package com.foodxever.dto;

import java.time.LocalDateTime;

public record ReservaApiDTO(Long id, String cliente, String producto, String establecimiento,
                            int cantidad, double total, String estado, LocalDateTime fechaCreacion) {
}
