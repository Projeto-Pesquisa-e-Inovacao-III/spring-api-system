package com.spring.ApiSystem.domain.agendamento.dto.response;

import com.spring.ApiSystem.domain.resumoagendamento.enums.GrupoMuscular;

public record ResDistribuicaoMuscularItemDTO(
        GrupoMuscular grupoMuscular,
        int quantidade,
        double percentual
) {}
