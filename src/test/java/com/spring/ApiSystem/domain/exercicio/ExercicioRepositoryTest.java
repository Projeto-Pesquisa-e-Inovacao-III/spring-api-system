package com.spring.ApiSystem.domain.exercicio;

import com.spring.ApiSystem.domain.equipamento.Equipamento;
import com.spring.ApiSystem.domain.exercicio.dto.ExercicioCandidatoDTO;
import com.spring.ApiSystem.domain.musculo.Musculo;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(properties = "spring.profiles.active=test")
@ActiveProfiles("test")
@Transactional
class ExercicioRepositoryTest {

    @Autowired
    private ExercicioRepository exercicioRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void buscaTodosOsCandidatosElegiveisSemLimiteGlobal() {
        Musculo chest = persistirMusculo("chest");
        Musculo back = persistirMusculo("back");
        Musculo triceps = persistirMusculo("triceps");
        Equipamento bodyWeight = persistirEquipamento("body weight");
        Equipamento dumbbell = persistirEquipamento("dumbbell");

        for (int i = 1; i <= 35; i++) {
            Exercicio exercicio = persistirExercicio("Push-up " + i, bodyWeight);
            associarMusculo(exercicio, chest, "principal");
        }

        Exercicio dumbbellPress = persistirExercicio("Dumbbell press", dumbbell);
        associarMusculo(dumbbellPress, chest, "principal");

        Exercicio row = persistirExercicio("Row", bodyWeight);
        associarMusculo(row, back, "principal");
        associarMusculo(row, chest, "secundario");

        Exercicio tricepsExercise = persistirExercicio("Triceps extension", bodyWeight);
        associarMusculo(tricepsExercise, triceps, "principal");
        associarMusculo(tricepsExercise, chest, "secundario");

        entityManager.flush();

        List<ExercicioCandidatoDTO> todos = exercicioRepository
                .buscarCandidatosPorMusculosPrincipais(
                        List.of("chest", "back"),
                        false
                );
        List<ExercicioCandidatoDTO> pesoCorporal = exercicioRepository
                .buscarCandidatosPorMusculosPrincipais(
                        List.of("chest", "back"),
                        true
                );
        List<ExercicioCandidatoDTO> somenteChest = exercicioRepository
                .buscarCandidatosPorMusculosPrincipais(List.of("chest"), false);

        assertEquals(37, todos.size());
        assertEquals(36, pesoCorporal.size());
        assertEquals(36, somenteChest.size());
        assertTrue(todos.stream().anyMatch(e -> e.nome().equals("Row")
                && e.musculoPrincipal().equals("back")));
        assertTrue(todos.stream().noneMatch(e -> e.nome().equals("Triceps extension")));
        assertTrue(pesoCorporal.stream().noneMatch(e -> e.nome().equals("Dumbbell press")));
    }

    private Musculo persistirMusculo(String nome) {
        Musculo musculo = new Musculo(null, nome);
        entityManager.persist(musculo);
        return musculo;
    }

    private Equipamento persistirEquipamento(String nome) {
        Equipamento equipamento = new Equipamento(null, nome);
        entityManager.persist(equipamento);
        return equipamento;
    }

    private Exercicio persistirExercicio(String nome, Equipamento equipamento) {
        Exercicio exercicio = new Exercicio(
                null,
                nome,
                nome + ".gif",
                "Instruções",
                null,
                equipamento
        );
        entityManager.persist(exercicio);
        return exercicio;
    }

    private void associarMusculo(Exercicio exercicio, Musculo musculo, String tipo) {
        entityManager.persist(new ExercicioMusculo(exercicio, musculo, tipo));
    }
}
