package com.spring.ApiSystem.domain.recomendacaotreino.mapper;

import com.spring.ApiSystem.domain.exercicio.dto.ExercicioCandidatoDTO;
import com.spring.ApiSystem.domain.resumoagendamento.enums.GrupoMuscular;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TreinoLlmMapperTest {

    private final TreinoLlmMapper mapper = new TreinoLlmMapper();

    @Test
    void normalizaNomesDosGruposSelecionadosPelaIa() {
        List<String> nomes = mapper.normalizarNomesMusculares(List.of(
                GrupoMuscular.CHEST,
                GrupoMuscular.LOWER_ABS
        ));

        assertTrue(nomes.contains("chest"));
        assertTrue(nomes.contains("lower abs"));
        assertFalse(nomes.contains("latissimus dorsi"));
    }

    @Test
    void formataGruposSelecionadosComTraducaoPortuguesa() {
        String grupos = mapper.formatarGruposTraduzidos(List.of(
                GrupoMuscular.CHEST,
                GrupoMuscular.LOWER_ABS
        ));

        assertTrue(grupos.contains("Peito"));
        assertTrue(grupos.contains("Abdômen inferior"));
        assertFalse(grupos.contains("CHEST"));
        assertFalse(grupos.contains("LOWER_ABS"));
    }

    @Test
    void formataExerciciosComDadosDoCatalogo() {
        String resultado = mapper.formatarExercicios(List.of(
                new ExercicioCandidatoDTO(
                        "Agachamento",
                        "quadriceps",
                        "body weight"
                )
        ));

        assertTrue(resultado.contains("Agachamento"));
        assertTrue(resultado.contains("quadriceps"));
        assertTrue(resultado.contains("body weight"));
        assertFalse(resultado.contains("Instruções"));
    }
}
