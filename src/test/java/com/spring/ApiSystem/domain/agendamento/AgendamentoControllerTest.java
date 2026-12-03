package com.spring.ApiSystem.domain.agendamento;

import com.spring.ApiSystem.domain.resumoagendamento.dto.req.ReqCadastrarResumoAgendamentoDTO;
import com.spring.ApiSystem.domain.resumoagendamento.enums.GrupoMuscular;
import com.spring.ApiSystem.domain.agendamento.dto.response.ResMetricasTreinoAlunoDTO;
import com.spring.ApiSystem.shared.service.PageableService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes do AgendamentoController - Confirmar Conclusao")
class AgendamentoControllerTest {

    @Mock
    private AgendamentoService agendamentoService;

    @Mock
    private PageableService pageableService;

    @InjectMocks
    private AgendamentoController agendamentoController;

    @Test
    @DisplayName("PUT /agendamentos/{id}/confirmar-conclusao - Deve retornar 204")
    void deveConfirmarConclusaoComNoContent() {
        ReqCadastrarResumoAgendamentoDTO dto = new ReqCadastrarResumoAgendamentoDTO(
                "Resumo da aula",
                List.of(GrupoMuscular.CHEST)
        );

        ResponseEntity<Void> response = agendamentoController.confirmarConclusao(1L, dto);

        assertEquals(204, response.getStatusCode().value());
        verify(agendamentoService).confirmarConclusao(1L, dto);
    }

    @Test
    @DisplayName("GET /api/agendamentos/{alunoId}/metricas-treino - Deve repassar dias padrão")
    void deveConsultarMetricasComDiasPadrao() {
        ResMetricasTreinoAlunoDTO dto = new ResMetricasTreinoAlunoDTO(
                42L, 90, null, null, 0, 0.0, 0, List.of()
        );
        when(agendamentoService.consultarMetricasTreinoAluno(42L, 90)).thenReturn(dto);

        ResponseEntity<ResMetricasTreinoAlunoDTO> response =
                agendamentoController.consultarMetricasTreinoAluno(42L, 90);

        assertEquals(200, response.getStatusCode().value());
        assertEquals(dto, response.getBody());
        verify(agendamentoService).consultarMetricasTreinoAluno(42L, 90);
    }

    @Test
    @DisplayName("GET /api/agendamentos/{alunoId}/metricas-treino?dias=30 - Deve repassar dias")
    void deveConsultarMetricasComDiasCustomizado() {
        agendamentoController.consultarMetricasTreinoAluno(42L, 30);

        verify(agendamentoService).consultarMetricasTreinoAluno(42L, 30);
    }
}
