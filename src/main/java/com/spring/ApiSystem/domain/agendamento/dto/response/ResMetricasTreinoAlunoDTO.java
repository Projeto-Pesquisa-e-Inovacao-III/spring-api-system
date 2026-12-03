package com.spring.ApiSystem.domain.agendamento.dto.response;

import java.time.LocalDate;
import java.util.List;

public record ResMetricasTreinoAlunoDTO(
        Long alunoId,
        int periodoDias,
        LocalDate dataInicio,
        LocalDate dataFim,
        int totalTreinosConcluidos,
        double frequenciaSemanal,
        int maxTreinosGrupo,
        List<ResDistribuicaoMuscularItemDTO> distribuicaoMuscular
) {}
