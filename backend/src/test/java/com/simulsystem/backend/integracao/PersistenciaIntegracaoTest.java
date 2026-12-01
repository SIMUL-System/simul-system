package com.simulsystem.backend.integracao;

import com.simulsystem.backend.business.cronograma.model.Cronograma;
import com.simulsystem.backend.business.cronograma.repository.CronogramaRepository;
import com.simulsystem.backend.business.notificacao.model.CanalNotificacao;
import com.simulsystem.backend.business.notificacao.model.HistoricoNotificacao;
import com.simulsystem.backend.business.notificacao.model.StatusNotificacao;
import com.simulsystem.backend.business.notificacao.repository.HistoricoNotificacaoRepository;
import com.simulsystem.backend.business.rota.model.AreaAtendida;
import com.simulsystem.backend.business.rota.repository.AreaAtendidaRepository;
import com.simulsystem.backend.business.usuario.model.PerfilUsuario;
import com.simulsystem.backend.business.usuario.model.Usuario;
import com.simulsystem.backend.business.usuario.repository.UsuarioRepository;
import com.simulsystem.backend.core.security.CriptografiaDados;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Teste de integração com o PostgreSQL de verdade: repositórios, consultas
 * JPQL, conversor de criptografia e restrições do banco funcionando juntos.
 * Cada teste roda numa transação desfeita no fim (nada fica gravado).
 */
@Tag("integracao")
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PersistenciaIntegracaoTest {

    @Autowired
    private AreaAtendidaRepository areaAtendidaRepository;

    @Autowired
    private CronogramaRepository cronogramaRepository;

    @Autowired
    private UsuarioRepository usuarioRepository;

    @Autowired
    private HistoricoNotificacaoRepository historicoNotificacaoRepository;

    @Autowired
    private CriptografiaDados criptografia;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void consultaPublicaEncontraBairroDaV5SemDiferenciarMaiusculas() {
        AreaAtendida area = umBairroDe("Senador Canedo");

        Optional<AreaAtendida> encontrada = areaAtendidaRepository
                .findByCidade_NomeIgnoreCaseAndBairroIgnoreCaseAndRota_AtivoTrue("senador canedo", area.getBairro());

        assertTrue(encontrada.isPresent());
        assertEquals(area.getId(), encontrada.get().getId());
    }

    @Test
    void cronogramasDaRotaVemComCidadeParaCalcularOInicioDaColeta() {
        AreaAtendida area = umBairroDe("Goiânia");

        List<Cronograma> cronogramas = cronogramaRepository.findByRotaIdAndAtivoTrue(area.getRota().getId());

        assertFalse(cronogramas.isEmpty());
        // Sem horário informado, o início vem da faixa do turno da cidade (JOIN FETCH da cidade).
        cronogramas.forEach(cronograma -> assertNotNull(cronograma.horarioReferencia()));
    }

    @Test
    void emailFicaCifradoNoBancoEAbreNormalmentePelaAplicacao() {
        String email = "integracao-" + UUID.randomUUID().toString().substring(0, 8) + "@simul-teste.local";
        Usuario usuario = usuarioRepository.saveAndFlush(novoUsuario(email));

        String gravadoNoBanco = jdbcTemplate.queryForObject(
                "SELECT email FROM usuarios WHERE id = ?", String.class, usuario.getId());

        assertNotEquals(email, gravadoNoBanco);
        assertFalse(gravadoNoBanco.contains("@"));

        Usuario lido = usuarioRepository.findByEmailHash(criptografia.indiceEmail(email)).orElseThrow();
        assertEquals(email, lido.getEmail());
    }

    @Test
    void bancoImpedeLembreteDuplicadoParaAMesmaColetaECanal() {
        Usuario usuario = usuarioRepository.saveAndFlush(
                novoUsuario("dedup-" + UUID.randomUUID().toString().substring(0, 8) + "@simul-teste.local"));
        AreaAtendida area = umBairroDe("Trindade");
        LocalDateTime coleta = LocalDateTime.of(2026, 12, 7, 7, 0);

        historicoNotificacaoRepository.saveAndFlush(novoHistorico(usuario, area, coleta));

        assertThrows(DataIntegrityViolationException.class,
                () -> historicoNotificacaoRepository.saveAndFlush(novoHistorico(usuario, area, coleta)));
    }

    @Test
    void bancoImpedeOMesmoBairroDuasVezesNaCidade() {
        AreaAtendida existente = umBairroDe("Aparecida de Goiânia");

        AreaAtendida repetida = new AreaAtendida();
        repetida.setCidade(existente.getCidade());
        repetida.setRota(existente.getRota());
        repetida.setBairro(existente.getBairro());

        assertThrows(DataIntegrityViolationException.class, () -> areaAtendidaRepository.saveAndFlush(repetida));
    }

    private AreaAtendida umBairroDe(String cidade) {
        return areaAtendidaRepository.listarDeRotasAtivas().stream()
                .filter(area -> cidade.equals(area.getCidade().getNome()))
                .findFirst()
                .orElseThrow(() -> new AssertionError("A V5 deveria ter bairros de " + cidade));
    }

    private Usuario novoUsuario(String email) {
        Usuario usuario = new Usuario();
        usuario.setNome("Teste de Integração");
        usuario.setEmail(email);
        usuario.setEmailHash(criptografia.indiceEmail(email));
        usuario.setSenha("$2a$10$abcdefghijklmnopqrstuuJ0d9Xv3bq2cXqZ1nS5x8Q2s4cH7gC6a");
        usuario.setPerfil(PerfilUsuario.USUARIO);
        usuario.setAtivo(true);
        usuario.setEmailVerificado(true);
        return usuario;
    }

    private HistoricoNotificacao novoHistorico(Usuario usuario, AreaAtendida area, LocalDateTime coleta) {
        HistoricoNotificacao historico = new HistoricoNotificacao();
        historico.setUsuario(usuario);
        historico.setRota(area.getRota());
        historico.setDataHoraColeta(coleta);
        historico.setCanal(CanalNotificacao.EMAIL);
        historico.setStatus(StatusNotificacao.PENDENTE);
        historico.setNumeroTentativas(0);
        return historico;
    }
}
