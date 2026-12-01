package com.simulsystem.backend.sistema;

import com.simulsystem.backend.business.cronograma.model.Cronograma;
import com.simulsystem.backend.business.cronograma.service.CronogramaService;
import com.simulsystem.backend.business.notificacao.service.CicloNotificacaoService;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MvcResult;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.emptyString;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Teste de sistema: a jornada completa do morador, do primeiro acesso à
 * exclusão da conta, passando pelo envio automático do lembrete.
 *
 * <ol>
 *   <li>consulta pública da coleta (sem login);</li>
 *   <li>cadastro com aceite dos termos, confirmação do e-mail pelo link e login;</li>
 *   <li>preferência de lembrete por e-mail para o bairro consultado;</li>
 *   <li>ciclo do agendador no horário do lembrete: o e-mail sai uma vez só;</li>
 *   <li>recuperação de senha pelo link e login com a senha nova;</li>
 *   <li>cópia dos dados (LGPD) com o lembrete enviado;</li>
 *   <li>exclusão da conta: o login deixa de funcionar.</li>
 * </ol>
 */
@Tag("sistema")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FluxoMoradorSistemaTest extends FluxoDeSistemaBase {

    private static final ZoneId SAO_PAULO = ZoneId.of("America/Sao_Paulo");
    private static final int ANTECEDENCIA_HORAS = 2;
    private static final String NOVA_SENHA = "NovaSenhaDeTeste456!";

    private static final Map<String, DayOfWeek> DIAS = Map.of(
            "SEGUNDA", DayOfWeek.MONDAY,
            "TERCA", DayOfWeek.TUESDAY,
            "QUARTA", DayOfWeek.WEDNESDAY,
            "QUINTA", DayOfWeek.THURSDAY,
            "SEXTA", DayOfWeek.FRIDAY,
            "SABADO", DayOfWeek.SATURDAY,
            "DOMINGO", DayOfWeek.SUNDAY
    );

    @Autowired
    private CicloNotificacaoService cicloNotificacaoService;

    @Autowired
    private CronogramaService cronogramaService;

    @Test
    void moradorConsultaSeCadastraRecebeOLembreteExportaOsDadosEExcluiAConta() throws Exception {
        // 1. Consulta pública: lista de bairros e a coleta de um deles, sem login.
        MvcResult areas = mockMvc.perform(get("/api/rotas/areas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", not(hasSize(0))))
                .andReturn();

        String cidade = JsonPath.read(corpo(areas), "$[0].cidade");
        String bairro = JsonPath.read(corpo(areas), "$[0].bairro");

        MvcResult consulta = mockMvc.perform(get("/api/rotas/consulta")
                        .param("cidade", cidade)
                        .param("bairro", bairro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nomeRota", not(emptyString())))
                .andExpect(jsonPath("$.cronogramas", not(hasSize(0))))
                .andReturn();

        Integer areaAtendidaId = JsonPath.read(corpo(consulta), "$.areaAtendidaId");
        Integer rotaId = JsonPath.read(corpo(consulta), "$.rotaId");
        String nomeRota = JsonPath.read(corpo(consulta), "$.nomeRota");

        // 2. Cadastro, confirmação pelo link do e-mail e login.
        String email = emailUnico("morador");
        String token = criarContaConfirmadaEEntrar("Morador de Teste", email);

        mockMvc.perform(get("/api/usuarios/me").header(HttpHeaders.AUTHORIZATION, bearer(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.perfil").value("USUARIO"));

        // 3. Preferência: lembrete por e-mail, 2 horas antes, para o bairro consultado.
        mockMvc.perform(post("/api/notificacoes/preferencias")
                        .header(HttpHeaders.AUTHORIZATION, bearer(token))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"areaAtendidaId": %d, "emailAtivo": true,
                                 "webPushAtivo": false, "antecedenciaHoras": %d}
                                """.formatted(areaAtendidaId, ANTECEDENCIA_HORAS)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.bairro").value(bairro));

        // 4. Agendador no minuto em que o lembrete vence (próxima coleta da rota − 2 h).
        LocalDateTime referencia = minutoDoLembrete(rotaId.longValue());

        cicloNotificacaoService.executar(referencia);
        // Um segundo ciclo no mesmo minuto (ou dentro da janela) não repete o envio.
        cicloNotificacaoService.executar(referencia.plusMinutes(1));

        verify(emailGateway, times(1)).enviar(eq(email), eq("SIMUL - Lembrete de coleta"), contains(nomeRota));

        // 5. Esqueci minha senha: link por e-mail, senha nova e login com ela.
        mockMvc.perform(post("/api/usuarios/recuperar-senha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\"}".formatted(email)))
                .andExpect(status().isOk());

        String tokenRecuperacao = tokenDoUltimoEmail(email, "/redefinir-senha?token=");

        mockMvc.perform(post("/api/usuarios/redefinir-senha")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"token": "%s", "novaSenha": "%s", "confirmacaoSenha": "%s"}
                                """.formatted(tokenRecuperacao, NOVA_SENHA, NOVA_SENHA)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sucesso").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"senha\": \"%s\"}".formatted(email, SENHA)))
                .andExpect(status().isUnauthorized());

        String tokenNovo = entrar(email, NOVA_SENHA);

        // 6. Cópia dos dados (LGPD): conta, preferência e o lembrete enviado.
        mockMvc.perform(get("/api/usuarios/me/dados").header(HttpHeaders.AUTHORIZATION, bearer(tokenNovo)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conta.email").value(email))
                .andExpect(jsonPath("$.preferencia.bairro").value(bairro))
                .andExpect(jsonPath("$.ultimosLembretes", hasSize(1)))
                .andExpect(jsonPath("$.ultimosLembretes[0].situacao").value("ENVIADO"));

        // 7. Exclusão da conta: depois dela, o login não funciona mais.
        excluirConta(tokenNovo, NOVA_SENHA);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\": \"%s\", \"senha\": \"%s\"}".formatted(email, NOVA_SENHA)))
                .andExpect(status().isUnauthorized());
    }

    /**
     * Minuto em que o lembrete da próxima coleta da rota vence: o início da
     * coleta (horário informado ou começo do turno na cidade) menos a antecedência.
     * Usa uma data a partir de amanhã para não depender do horário em que o teste roda.
     */
    private LocalDateTime minutoDoLembrete(Long rotaId) {
        List<Cronograma> ativos = cronogramaService.buscarAtivosPorRota(rotaId);
        assertFalse(ativos.isEmpty(), "A rota escolhida precisa ter pelo menos uma coleta ativa.");

        Cronograma coleta = ativos.getFirst();
        LocalDate dia = LocalDate.now(SAO_PAULO)
                .plusDays(1)
                .with(TemporalAdjusters.nextOrSame(DIAS.get(coleta.getDiaSemana().name())));

        return dia.atTime(coleta.horarioReferencia()).minusHours(ANTECEDENCIA_HORAS);
    }
}
