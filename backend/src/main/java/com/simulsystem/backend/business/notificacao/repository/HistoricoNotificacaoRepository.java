package com.simulsystem.backend.business.notificacao.repository;

import com.simulsystem.backend.business.notificacao.model.CanalNotificacao;
import com.simulsystem.backend.business.notificacao.model.HistoricoNotificacao;
import com.simulsystem.backend.business.notificacao.model.StatusNotificacao;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;

/** Acesso ao histórico de lembretes. */
public interface HistoricoNotificacaoRepository
        extends JpaRepository<HistoricoNotificacao, Long> {
    /** Esse lembrete já foi reservado ou enviado? */
    boolean existsByUsuarioIdAndRotaIdAndDataHoraColetaAndCanal(
            Long usuarioId,
            Long rotaId,
            LocalDateTime dataHoraColeta,
            CanalNotificacao canal
    );

    /** Todos os lembretes do usuário, do mais recente ao mais antigo, com a rota (cópia dos dados, LGPD). */
    @EntityGraph(attributePaths = "rota")
    List<HistoricoNotificacao> findByUsuarioIdOrderByDataHoraColetaDesc(Long usuarioId);

    /** Quantos lembretes estão na situação informada (métrica simul.lembretes). */
    long countByStatus(StatusNotificacao status);

    /** Apaga o histórico do usuário (exclusão da conta). */
    void deleteByUsuarioId(Long usuarioId);

    /** Falhas com tentativa agendada até a referência e abaixo do limite. */
    @Query("""
            SELECT h
            FROM HistoricoNotificacao h
            JOIN FETCH h.usuario u
            JOIN FETCH h.rota r
            WHERE h.status = :status
              AND h.proximaTentativa IS NOT NULL
              AND h.proximaTentativa <= :referencia
              AND h.numeroTentativas < :limiteTentativas
            ORDER BY h.proximaTentativa ASC, h.id ASC
            """)
    List<HistoricoNotificacao> buscarFalhasElegiveisParaRetry(
            @Param("status") StatusNotificacao status,
            @Param("referencia") LocalDateTime referencia,
            @Param("limiteTentativas") Integer limiteTentativas
    );

    /**
     * Reservas que ficaram PENDENTE (o processo caiu entre reservar e enviar).
     * Só as criadas até o limite informado, para não pegar um envio em andamento.
     */
    @Query("""
            SELECT h
            FROM HistoricoNotificacao h
            JOIN FETCH h.usuario u
            JOIN FETCH h.rota r
            WHERE h.status = :status
              AND h.dataCriacao <= :criadoAte
            ORDER BY h.dataCriacao ASC, h.id ASC
            """)
    List<HistoricoNotificacao> buscarPendentesAbandonados(
            @Param("status") StatusNotificacao status,
            @Param("criadoAte") LocalDateTime criadoAte
    );
}
