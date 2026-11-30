package com.simulsystem.backend.business.rota.validation;

import com.simulsystem.backend.business.rota.model.AreaAtendida;
import com.simulsystem.backend.business.rota.repository.AreaAtendidaRepository;
import com.simulsystem.backend.core.exception.AreaAtendidaNaoEncontradaException;
import com.simulsystem.backend.core.exception.GeometriaGeoJsonInvalidaException;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.ObjectMapper;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AreaAtendidaValidationTest {

    @Mock
    private AreaAtendidaRepository areaAtendidaRepository;

    private AreaAtendidaValidation areaAtendidaValidation;
    private ObjectMapper objectMapper;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();

        areaAtendidaValidation = new AreaAtendidaValidation(areaAtendidaRepository, objectMapper);
    }

    @Test
    void deveRetornarAreaQuandoRotaEstiverAtiva() {
        String cidade = "Senador Canedo";
        String bairro = "Jardim Nova Goiânia";

        AreaAtendida areaAtendida = new AreaAtendida();

        when(
                areaAtendidaRepository
                        .findByCidade_NomeIgnoreCaseAndBairroIgnoreCaseAndRota_AtivoTrue(cidade, bairro)
        ).thenReturn(Optional.of(areaAtendida));

        AreaAtendida resultado = areaAtendidaValidation.buscarAreaAtendidaComRotaAtiva(cidade, bairro);

        assertSame(areaAtendida, resultado);

        verify(areaAtendidaRepository).findByCidade_NomeIgnoreCaseAndBairroIgnoreCaseAndRota_AtivoTrue(cidade, bairro);
    }

    @Test
    void deveLancarExcecaoQuandoNaoExistirRotaAtivaParaArea() {
        String cidade = "Senador Canedo";
        String bairro = "Jardim Nova Goiânia";

        when(
                areaAtendidaRepository
                        .findByCidade_NomeIgnoreCaseAndBairroIgnoreCaseAndRota_AtivoTrue(cidade, bairro)
        ).thenReturn(Optional.empty());

        assertThrows(
                AreaAtendidaNaoEncontradaException.class,
                () ->
                        areaAtendidaValidation
                                .buscarAreaAtendidaComRotaAtiva(cidade, bairro)
        );

        verify(areaAtendidaRepository).findByCidade_NomeIgnoreCaseAndBairroIgnoreCaseAndRota_AtivoTrue(cidade, bairro);
    }

    @Test
    void deveAceitarPolygonEMultiPolygon() {
        assertDoesNotThrow(() -> areaAtendidaValidation.validarGeometriaGeoJson(
                "{\"type\":\"Polygon\",\"coordinates\":[[[-49.1,-16.7],[-49.0,-16.7],[-49.0,-16.6],[-49.1,-16.7]]]}"));
        assertDoesNotThrow(() -> areaAtendidaValidation.validarGeometriaGeoJson(
                "{\"type\":\"MultiPolygon\",\"coordinates\":[[[[-49.1,-16.7],[-49.0,-16.7],[-49.1,-16.7]]]]}"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"type\":\"Point\",\"coordinates\":[-49.1,-16.7]}",
            "{\"type\":\"Polygon\"}",
            "{\"type\":\"Polygon\",\"coordinates\":[]}",
            "{\"coordinates\":[[[0,0]]]}",
            "[1, 2, 3]",
            "isto não é json"
    })
    void deveRecusarGeometriaInvalida(String geometria) {
        assertThrows(GeometriaGeoJsonInvalidaException.class,
                () -> areaAtendidaValidation.validarGeometriaGeoJson(geometria));
    }
}
