package com.spring.ApiSystem.domain.exercicio;

import com.spring.ApiSystem.domain.exercicio.dto.ExercicioCandidatoDTO;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ExercicioRepository extends JpaRepository<Exercicio, Long> {
    Optional<Exercicio> findByNameAndGifUrl(String name, String gifUrl);

    @Query("""
            select new com.spring.ApiSystem.domain.exercicio.dto.ExercicioCandidatoDTO(
                e.name, m.name, eq.name
            )
            from Exercicio e
            join e.musculos em
            join em.musculo m
            left join e.equipamento eq
            where lower(m.name) in :muscleNames
              and em.type = 'principal'
              and (:bodyWeightOnly = false or lower(eq.name) = 'body weight')
            order by lower(m.name), lower(e.name)
            """)
    List<ExercicioCandidatoDTO> buscarCandidatosPorMusculosPrincipais(
            @Param("muscleNames") List<String> muscleNames,
            @Param("bodyWeightOnly") boolean bodyWeightOnly
    );
}
