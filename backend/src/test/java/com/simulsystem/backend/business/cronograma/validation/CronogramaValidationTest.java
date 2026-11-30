package com.simulsystem.backend.business.cronograma.validation;

import com.simulsystem.backend.business.cronograma.model.Cronograma;
import com.simulsystem.backend.business.cronograma.model.DiaSemana;
import com.simulsystem.backend.business.cronograma.model.Turno;
import com.simulsystem.backend.business.cronograma.repository.CronogramaRepository;
import com.simulsystem.backend.core.exception.CronogramaNaoEncontradoException;
import com.simulsystem.backend.core.exception.HorarioCronogramaInvalidoException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalTime;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

/** Regras do cronograma: turno, horários, repetição na semana e busca em lote. */
@ExtendWith(MockitoExtension.class)
class CronogramaValidationTest {

    @Mock
    private CronogramaRepository cronogramaRepository;

    @InjectMocks
    private CronogramaValidation cronogramaValidation;

    /* ---------- turno e horários ---------- */

    @Test
    void deveAceitarSoOTurnoSemHorario() {
        assertEquals(Turno.NOTURNO, cronogramaValidation.resolverTurno(Turno.NOTURNO, null, null));
    }

    @Test
    void deveDeduzirOTurnoDoHorarioDeInicio() {
        assertEquals(Turno.DIURNO, cronogramaValidation.resolverTurno(null, LocalTime.of(6, 0), LocalTime.of(12, 0)));
        assertEquals(Turno.NOTURNO, cronogramaValidation.resolverTurno(null, LocalTime.of(18, 0), LocalTime.of(23, 59)));
        assertEquals(Turno.NOTURNO, cronogramaValidation.resolverTurno(null, LocalTime.of(2, 0), LocalTime.of(5, 0)));
    }

    @Test
    void deveManterOTurnoInformadoMesmoComHorario() {
        assertEquals(Turno.DIURNO, cronogramaValidation.resolverTurno(Turno.DIURNO, LocalTime.of(17, 0), LocalTime.of(19, 0)));
    }

    @Test
    void deveRecusarColetaSemTurnoESemHorario() {
        assertThrows(HorarioCronogramaInvalidoException.class, () -> cronogramaValidation.resolverTurno(null, null, null));
    }

    @Test
    void deveRecusarSoUmDosHorarios() {
        assertThrows(HorarioCronogramaInvalidoException.class,
                () -> cronogramaValidation.resolverTurno(Turno.DIURNO, LocalTime.of(7, 0), null));
        assertThrows(HorarioCronogramaInvalidoException.class,
                () -> cronogramaValidation.resolverTurno(Turno.DIURNO, null, LocalTime.of(7, 0)));
    }

    @Test
    void deveAceitarDiurnoENoturnoNoMesmoDia() {
        assertDoesNotThrow(() -> cronogramaValidation.validarColetasSemRepeticao(
                List.of(DiaSemana.SEGUNDA, DiaSemana.SEGUNDA), List.of(Turno.DIURNO, Turno.NOTURNO)));
    }

    @Test
    void deveRecusarMesmoDiaETurnoRepetidos() {
        assertThrows(HorarioCronogramaInvalidoException.class, () -> cronogramaValidation.validarColetasSemRepeticao(
                List.of(DiaSemana.SEGUNDA, DiaSemana.SEGUNDA), List.of(Turno.NOTURNO, Turno.NOTURNO)));
    }

    /* ---------- busca em lote ---------- */

    @Test
    void deveRetornarCronogramasQuandoTodosExistem() {
        Set<Long> ids = new LinkedHashSet<>(List.of(1L, 2L));
        when(cronogramaRepository.findAllById(ids))
                .thenReturn(List.of(comId(1L), comId(2L)));

        assertEquals(2, cronogramaValidation.buscarCronogramasExistentes(List.of(1L, 2L)).size());
    }

    @Test
    void deveIgnorarIdsRepetidos() {
        Set<Long> ids = new LinkedHashSet<>(List.of(3L));
        when(cronogramaRepository.findAllById(ids))
                .thenReturn(List.of(comId(3L)));

        assertEquals(1, cronogramaValidation.buscarCronogramasExistentes(List.of(3L, 3L)).size());
    }

    @Test
    void deveListarIdsAusentesNaMensagem() {
        Set<Long> ids = new LinkedHashSet<>(List.of(1L, 7L, 9L));
        when(cronogramaRepository.findAllById(ids))
                .thenReturn(List.of(comId(1L)));

        CronogramaNaoEncontradoException erro = assertThrows(
                CronogramaNaoEncontradoException.class,
                () -> cronogramaValidation.buscarCronogramasExistentes(List.of(1L, 7L, 9L))
        );

        assertTrue(erro.getMessage().contains("7, 9"));
    }

    private Cronograma comId(Long id) {
        Cronograma cronograma = new Cronograma();
        cronograma.setId(id);
        return cronograma;
    }
}
