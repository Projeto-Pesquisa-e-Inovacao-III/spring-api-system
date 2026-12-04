package com.spring.ApiSystem.domain.recomendacaotreino.dto;

import com.spring.ApiSystem.domain.resumoagendamento.enums.GrupoMuscular;

import java.util.List;

public record SelecaoGruposMuscularesDTO(List<GrupoMuscular> gruposMusculares) {
}
