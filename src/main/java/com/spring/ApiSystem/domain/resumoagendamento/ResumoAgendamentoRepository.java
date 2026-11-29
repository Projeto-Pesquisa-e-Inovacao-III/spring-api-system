package com.spring.ApiSystem.domain.resumoagendamento;

import org.springframework.data.domain.Page;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import com.spring.ApiSystem.domain.agendamento.enums.AgendamentoStatus;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface ResumoAgendamentoRepository extends JpaRepository<ResumoAgendamento, Long> {

    @Query("""
        SELECT r
        FROM resumo_agendamento r
        INNER JOIN r.agendamento a
        WHERE r.aluno.id = :alunoId
          AND a.status = :status
          AND a.data >= :dataInicio
          AND a.data <= :dataFim
    """)
    List<ResumoAgendamento> findByAlunoIdAndAgendamentoStatusAndPeriodo(
            @Param("alunoId") Long alunoId,
            @Param("status") AgendamentoStatus status,
            @Param("dataInicio") LocalDateTime dataInicio,
            @Param("dataFim") LocalDateTime dataFim
    );

    @Query("""
        SELECT r
        FROM resumo_agendamento r
        WHERE r.aluno.id = :alunoId AND
        r.personal.id = :personalId AND
        (:proximoId is null or r.id > :proximoId)
        ORDER BY r.agendamento.data DESC
    """)
    List<ResumoAgendamento> findByAlunoIdAndPersonalId(Long alunoId, Long personalId,
                                                       Long proximoId, Pageable pageable);

    @Query("""
    SELECT r
    FROM resumo_agendamento r
    INNER JOIN FETCH r.agendamento a
    INNER JOIN FETCH r.aluno al
    INNER JOIN FETCH r.personal p
    WHERE al.id = :alunoId
    ORDER BY a.data DESC
    """)
    Page<ResumoAgendamento> getResumosWithAgendamentoByAlunoId(@Param("alunoId") Long alunoId, Pageable pageable);
}
