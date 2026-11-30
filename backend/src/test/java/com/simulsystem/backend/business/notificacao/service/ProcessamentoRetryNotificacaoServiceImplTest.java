package com.simulsystem.backend.business.notificacao.service;

import com.simulsystem.backend.business.cronograma.service.CronogramaService;
import com.simulsystem.backend.business.notificacao.model.CanalNotificacao;
import com.simulsystem.backend.business.notificacao.model.HistoricoNotificacao;
import com.simulsystem.backend.business.notificacao.model.StatusNotificacao;
import com.simulsystem.backend.business.rota.model.Rota;
import com.simulsystem.backend.business.usuario.model.Usuario;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProcessamentoRetryNotificacaoServiceImplTest {

    @Mock
    private HistoricoNotificacaoService historicoNotificacaoService;

    @Mock
    private EnvioNotificacaoService envioNotificacaoService;

    @Mock
    private PreferenciaNotificacaoService preferenciaNotificacaoService;

    private ProcessamentoRetryNotificacaoServiceImpl service;

    private LocalDateTime referencia;

    @BeforeEach
    void setUp() {
        service = new ProcessamentoRetryNotificacaoServiceImpl(
                        historicoNotificacaoService,
                        envioNotificacaoService,
                        preferenciaNotificacaoService,
                        new MensagemLembrete(mock(CronogramaService.class)));

        // Os dois canais existem no servidor (o caso sem chaves VAPID tem teste próprio).
        lenient().when(envioNotificacaoService.canalDisponivel(any())).thenReturn(true);

        referencia = LocalDateTime.of(2026, 8, 17, 16, 5);
    }

    @Test
    void deveReenviarEmailQuandoRetryContinuarElegivel() {
        HistoricoNotificacao historico = criarHistoricoEmail(1L);

        when(historicoNotificacaoService
                .buscarFalhasElegiveisParaRetry(referencia))
                .thenReturn(List.of(historico));

        when(preferenciaNotificacaoService
                .podeReceber(3L, 1L, CanalNotificacao.EMAIL))
                .thenReturn(true);

        service.processar(referencia);

        verify(envioNotificacaoService).enviar(
                eq(CanalNotificacao.EMAIL),
                eq("usuario.teste@simul.local"),
                anyString(),
                anyString()
        );

        verify(historicoNotificacaoService)
                .marcarComoEnviado(1L, referencia);

        verify(historicoNotificacaoService, never())
                .marcarComoCancelado(anyLong());
    }

    @Test
    void deveCancelarRetryQuandoConfiguracaoAtualNaoPermitirEmail() {
        HistoricoNotificacao historico = criarHistoricoEmail(1L);

        when(historicoNotificacaoService
                .buscarFalhasElegiveisParaRetry(referencia))
                .thenReturn(List.of(historico));

        when(preferenciaNotificacaoService
                .podeReceber(3L, 1L, CanalNotificacao.EMAIL))
                .thenReturn(false);

        service.processar(referencia);

        verify(historicoNotificacaoService)
                .marcarComoCancelado(1L);

        verify(envioNotificacaoService, never()).enviar(any(), any(), any(), any());

        verify(historicoNotificacaoService, never())
                .marcarComoEnviado(anyLong(), any(LocalDateTime.class));

        verify(historicoNotificacaoService, never())
                .marcarComoFalha(anyLong(), anyString(), any(LocalDateTime.class));
    }

    @Test
    void deveRegistrarNovaFalhaQuandoRetryFalhar() {
        HistoricoNotificacao historico = criarHistoricoEmail(1L);

        when(historicoNotificacaoService
                .buscarFalhasElegiveisParaRetry(referencia))
                .thenReturn(List.of(historico));

        when(preferenciaNotificacaoService
                .podeReceber(3L, 1L, CanalNotificacao.EMAIL))
                .thenReturn(true);

        doThrow(new RuntimeException("SMTP indisponível")).when(envioNotificacaoService)
                .enviar(eq(CanalNotificacao.EMAIL), eq("usuario.teste@simul.local"), anyString(), anyString());

        service.processar(referencia);

        verify(historicoNotificacaoService)
                .marcarComoFalha(1L, "SMTP indisponível", referencia);

        verify(historicoNotificacaoService, never())
                .marcarComoEnviado(anyLong(), any(LocalDateTime.class));
    }

    @Test
    void naoDeveEnviarQuandoNaoExistiremRetriesElegiveis() {
        when(historicoNotificacaoService
                .buscarFalhasElegiveisParaRetry(referencia))
                .thenReturn(List.of());

        service.processar(referencia);

        verifyNoInteractions(envioNotificacaoService, preferenciaNotificacaoService);
    }

    @Test
    void deveContinuarProcessandoQuandoUmRetryGerarErroInesperado() {
        HistoricoNotificacao historicoInvalido = new HistoricoNotificacao();

        historicoInvalido.setId(1L);

        HistoricoNotificacao historicoValido = criarHistoricoEmail(2L);

        when(historicoNotificacaoService
                .buscarFalhasElegiveisParaRetry(referencia))
                .thenReturn(List.of(historicoInvalido, historicoValido));

        when(preferenciaNotificacaoService
                .podeReceber(3L, 1L, CanalNotificacao.EMAIL))
                .thenReturn(true);

        service.processar(referencia);

        verify(envioNotificacaoService).enviar(
                eq(CanalNotificacao.EMAIL),
                eq("usuario.teste@simul.local"),
                anyString(),
                anyString()
        );

        verify(historicoNotificacaoService)
                .marcarComoEnviado(2L, referencia);
    }

    @Test
    void deveRejeitarReferenciaNula() {
        assertThrows(IllegalArgumentException.class, () -> service.processar(null));

        verifyNoInteractions(historicoNotificacaoService, envioNotificacaoService, preferenciaNotificacaoService);
    }

    @Test
    void deveReenviarWebPushPeloMesmoCanalDaFalha() {
        HistoricoNotificacao historico = criarHistoricoEmail(5L);
        historico.setCanal(CanalNotificacao.WEB_PUSH);

        when(historicoNotificacaoService.buscarFalhasElegiveisParaRetry(referencia)).thenReturn(List.of(historico));
        when(preferenciaNotificacaoService.podeReceber(3L, 1L, CanalNotificacao.WEB_PUSH)).thenReturn(true);

        service.processar(referencia);

        verify(envioNotificacaoService).enviar(
                eq(CanalNotificacao.WEB_PUSH), eq("usuario.teste@simul.local"), anyString(), anyString());
        verify(historicoNotificacaoService).marcarComoEnviado(5L, referencia);
    }

    @Test
    void deveCancelarReenvioDeWebPushQuandoCanalForDesligado() {
        HistoricoNotificacao historico = criarHistoricoEmail(6L);
        historico.setCanal(CanalNotificacao.WEB_PUSH);

        when(historicoNotificacaoService.buscarFalhasElegiveisParaRetry(referencia)).thenReturn(List.of(historico));
        when(preferenciaNotificacaoService.podeReceber(3L, 1L, CanalNotificacao.WEB_PUSH)).thenReturn(false);

        service.processar(referencia);

        verify(historicoNotificacaoService).marcarComoCancelado(6L);
        verify(envioNotificacaoService, never()).enviar(any(), any(), any(), any());
    }

    private HistoricoNotificacao criarHistoricoEmail(Long id) {
        Usuario usuario = new Usuario();
        usuario.setId(3L);
        usuario.setNome("Usuário Teste SIMUL");
        usuario.setEmail("usuario.teste@simul.local");
        usuario.setAtivo(true);

        Rota rota = new Rota();
        rota.setId(1L);
        rota.setNome("Rota Jardim Nova Goiânia");
        rota.setAtivo(true);

        HistoricoNotificacao historico = new HistoricoNotificacao();

        historico.setId(id);
        historico.setUsuario(usuario);
        historico.setRota(rota);

        historico.setDataHoraColeta(LocalDateTime.of(2026, 8, 17, 19, 0));

        historico.setCanal(CanalNotificacao.EMAIL);

        historico.setStatus(StatusNotificacao.FALHA);

        historico.setNumeroTentativas(1);

        historico.setProximaTentativa(LocalDateTime.of(2026, 8, 17, 16, 5));

        return historico;
    }

    @Test
    void deveCancelarReenvioDeWebPushQuandoOServidorNaoTemChavesVapid() {
        HistoricoNotificacao historico = criarHistoricoEmail(7L);
        historico.setCanal(CanalNotificacao.WEB_PUSH);

        when(historicoNotificacaoService.buscarFalhasElegiveisParaRetry(referencia)).thenReturn(List.of(historico));
        when(envioNotificacaoService.canalDisponivel(CanalNotificacao.WEB_PUSH)).thenReturn(false);

        service.processar(referencia);

        verify(historicoNotificacaoService).marcarComoCancelado(7L);
        verify(envioNotificacaoService, never()).enviar(any(), any(), any(), any());
        verifyNoInteractions(preferenciaNotificacaoService);
    }
}
