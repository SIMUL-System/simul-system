package com.simulsystem.backend.sistema;

import com.simulsystem.backend.business.cronograma.repository.CronogramaRepository;
import com.simulsystem.backend.business.rota.repository.AreaAtendidaRepository;
import com.simulsystem.backend.business.rota.repository.RotaRepository;
import com.simulsystem.backend.business.usuario.model.PerfilUsuario;
import com.simulsystem.backend.business.usuario.model.Usuario;
import com.simulsystem.backend.business.usuario.repository.UsuarioRepository;
import com.simulsystem.backend.core.security.CriptografiaDados;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.UUID;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Teste de sistema: o administrador cadastra uma rota nova e o morador a
 * encontra na consulta pública; um usuário comum não entra no painel.
 *
 * <ol>
 *   <li>usuário comum recebe 403 no painel;</li>
 *   <li>administrador escolhe a cidade, cria a rota, inclui um bairro novo
 *       e define a semana de coleta por turno;</li>
 *   <li>a consulta pública mostra a rota, o tipo de coleta e a semana;</li>
 *   <li>ao desativar a rota, o bairro some da consulta (404).</li>
 * </ol>
 * No fim, a rota, o bairro, as coletas e as duas contas de teste são apagados.
 */
@Tag("sistema")
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class FluxoAdministradorSistemaTest extends FluxoDeSistemaBase {

    private static final String CIDADE = "Senador Canedo";

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private CriptografiaDados criptografia;

    @Autowired
    private RotaRepository rotaRepository;

    @Autowired
    private AreaAtendidaRepository areaAtendidaRepository;

    @Autowired
    private CronogramaRepository cronogramaRepository;

    private Long rotaCriadaId;
    private String emailAdmin;
    private String emailMorador;

    @Test
    void administradorCadastraRotaEOMoradorEncontraNaConsulta() throws Exception {
        String sufixo = UUID.randomUUID().toString().substring(0, 8);
        String nomeRota = "Rota de teste " + sufixo;
        String bairro = "Bairro de Teste " + sufixo;

        // 1. Usuário comum não acessa o painel.
        emailMorador = emailUnico("morador-painel");
        String tokenMorador = criarContaConfirmadaEEntrar("Morador de Teste", emailMorador);

        mockMvc.perform(get("/api/admin/rotas").header(HttpHeaders.AUTHORIZATION, bearer(tokenMorador)))
                .andExpect(status().isForbidden());

        // 2. Conta promovida a ADMIN (como na documentação: UPDATE usuarios SET perfil = 'ADMIN').
        emailAdmin = emailUnico("admin");
        cadastrar("Administrador de Teste", emailAdmin);
        confirmarEmail(emailAdmin);
        alterarPerfil(emailAdmin, PerfilUsuario.ADMIN);
        String tokenAdmin = entrar(emailAdmin, SENHA);

        // Seletor de cidade do painel.
        MvcResult cidades = mockMvc.perform(get("/api/admin/cidades")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenAdmin)))
                .andExpect(status().isOk())
                .andReturn();

        List<Integer> ids = JsonPath.read(corpo(cidades), "$[?(@.nome == '" + CIDADE + "')].id");
        Integer cidadeId = ids.getFirst();

        // Nova rota na cidade.
        MvcResult rota = mockMvc.perform(post("/api/admin/rotas")
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenAdmin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"nome": "%s", "descricao": "Criada pelo teste de sistema",
                                 "cidadeId": %d, "tipoColeta": "SELETIVA"}
                                """.formatted(nomeRota, cidadeId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.cidade").value(CIDADE))
                .andReturn();

        rotaCriadaId = ((Integer) JsonPath.read(corpo(rota), "$.id")).longValue();

        // Bairro novo na rota.
        mockMvc.perform(put("/api/admin/rotas/{id}/bairros", rotaCriadaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenAdmin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"cidade\": \"%s\", \"bairros\": [\"%s\"]}".formatted(CIDADE, bairro)))
                .andExpect(status().isOk());

        // Semana: segunda e quinta no turno diurno, quinta também no noturno.
        mockMvc.perform(put("/api/admin/cronogramas/rota/{id}", rotaCriadaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenAdmin))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"dias": [
                                  {"diaSemana": "SEGUNDA", "turno": "DIURNO"},
                                  {"diaSemana": "QUINTA", "turno": "DIURNO"},
                                  {"diaSemana": "QUINTA", "turno": "NOTURNO"}
                                ]}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)));

        // 3. Consulta pública, sem login: a rota aparece com o tipo e a semana.
        mockMvc.perform(get("/api/rotas/consulta").param("cidade", CIDADE).param("bairro", bairro))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nomeRota").value(nomeRota))
                .andExpect(jsonPath("$.tipoColeta").value("SELETIVA"))
                .andExpect(jsonPath("$.cronogramas", hasSize(3)))
                .andExpect(jsonPath("$.turnos").exists());

        // 4. Rota desativada: o bairro sai da consulta pública.
        mockMvc.perform(patch("/api/admin/rotas/{id}/status", rotaCriadaId)
                        .header(HttpHeaders.AUTHORIZATION, bearer(tokenAdmin))
                        .param("ativo", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativo").value(false));

        mockMvc.perform(get("/api/rotas/consulta").param("cidade", CIDADE).param("bairro", bairro))
                .andExpect(status().isNotFound());
    }

    /** Apaga o que o teste criou, mesmo se ele falhar no meio. */
    @AfterEach
    void limpar() throws Exception {
        if (rotaCriadaId != null) {
            cronogramaRepository.deleteAll(cronogramaRepository.findByRotaId(rotaCriadaId));
            areaAtendidaRepository.deleteAll(areaAtendidaRepository.findAll().stream()
                    .filter(area -> area.getRota() != null && rotaCriadaId.equals(area.getRota().getId()))
                    .toList());
            rotaRepository.deleteById(rotaCriadaId);
        }

        excluirContaDeTeste(emailAdmin);
        excluirContaDeTeste(emailMorador);
    }

    /** A conta ADMIN não pode se excluir pela API: volta a USUARIO e usa o fluxo normal. */
    private void excluirContaDeTeste(String email) throws Exception {
        if (email == null || usuarioRepository.findByEmailHash(criptografia.indiceEmail(email)).isEmpty()) {
            return;
        }

        alterarPerfil(email, PerfilUsuario.USUARIO);
        excluirConta(entrar(email, SENHA), SENHA);
    }

    private void alterarPerfil(String email, PerfilUsuario perfil) {
        Usuario usuario = usuarioRepository.findByEmailHash(criptografia.indiceEmail(email)).orElseThrow();
        usuario.setPerfil(perfil);
        usuarioRepository.save(usuario);
    }
}
