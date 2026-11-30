package com.simulsystem.backend.business.rota.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Corpo com o contorno da área em GeoJSON (Polygon ou MultiPolygon), até cerca de 1 MB de texto. */
public record AreaGeometriaRequestDTO(

        @NotBlank(message = "A geometria GeoJSON é obrigatória.")
        @Size(max = 1_000_000, message = "O contorno tem pontos demais. Simplifique o desenho e tente de novo.")
        String geometriaGeoJson

) {
}
