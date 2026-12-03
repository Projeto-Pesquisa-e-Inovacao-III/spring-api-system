package com.spring.ApiSystem.domain.agendamento;

import com.spring.ApiSystem.domain.agendamento.enums.AgendamentoStatus;
import com.spring.ApiSystem.domain.agendamento.events.AgendamentoEventPublisher;
import com.spring.ApiSystem.domain.agendamento.exception.AgendamentoStateException;
import com.spring.ApiSystem.domain.agendamento.mapper.AgendamentoMapper;
import com.spring.ApiSystem.domain.agendamento.state.AgendamentoPendentePersonalConcluir;
import com.spring.ApiSystem.domain.aluno.Aluno;
import com.spring.ApiSystem.domain.aluno.AlunoService;
import com.spring.ApiSystem.domain.endereco.Endereco;
import com.spring.ApiSystem.domain.endereco.EnderecoService;
import com.spring.ApiSystem.domain.historicoagendamento.HistoricoAgendamentoService;
import com.spring.ApiSystem.domain.historicoagendamento.dtos.request.ReqCadastrarHistoricoAgendamentoDTO;
import com.spring.ApiSystem.domain.personal.Personal;
import com.spring.ApiSystem.domain.personal.PersonalService;
import com.spring.ApiSystem.domain.produtocontratado.ProdutoContratadoService;
import com.spring.ApiSystem.domain.produtoexibicao.enums.TipoAula;
import com.spring.ApiSystem.domain.resumoagendamento.ResumoAgendamentoService;
import com.spring.ApiSystem.domain.resumoagendamento.ResumoAgendamento;
import com.spring.ApiSystem.domain.resumoagendamento.ResumoAgendamentoRepository;
import com.spring.ApiSystem.domain.resumoagendamento.dto.req.ReqCadastrarResumoAgendamentoDTO;
import com.spring.ApiSystem.domain.resumoagendamento.enums.GrupoMuscular;
import com.spring.ApiSystem.domain.agendamento.dto.response.ResMetricasTreinoAlunoDTO;
import com.spring.ApiSystem.domain.usuario.Usuario;
import com.spring.ApiSystem.domain.usuario.enums.Role;
import com.spring.ApiSystem.domain.usuario.security.JpaUserDetailsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import com.spring.ApiSystem.domain.usuario.exception.NaoAutorizadoException;
import com.spring.ApiSystem.shared.exception.CustomApiException;

@ExtendWith(MockitoExtension.class)
@DisplayName("Testes do AgendamentoService - Resumo Agendamento")
class AgendamentoServiceTest {

    @Mock
    private AgendamentoRepository agendamentoRepository;

    @Mock
    private PersonalService personalService;

    @Mock
    private ProdutoContratadoService produtoContratadoService;

    @Mock
    private AlunoService alunoService;

    @Mock
    private EnderecoService enderecoService;

    @Mock
    private ResumoAgendamentoService resumoAgendamentoService;

    @Mock
    private ResumoAgendamentoRepository resumoAgendamentoRepository;

    @Mock
    private AgendamentoMapper agendamentoMapper;

    @Mock
    private HistoricoAgendamentoService historicoAgendamentoService;

    @Mock
    private JpaUserDetailsService jpaUserDetailsService;

    @Mock
    private AgendamentoEventPublisher agendamentoEventPublisher;

    @InjectMocks
    private AgendamentoService agendamentoService;

    private Usuario usuarioPersonal;

    @BeforeEach
    void setUp() {
        usuarioPersonal = new Usuario();
        usuarioPersonal.setEmail("personal@email.com");
        usuarioPersonal.setRoles(Set.of(Role.PERSONAL));
    }

    @Test
    @DisplayName("Deve cadastrar resumo quando concluir agendamento pendente")
    void deveCadastrarResumoAoConfirmarConclusao() {
        Agendamento agendamento = criarAgendamentoPendente(LocalDateTime.now().minusHours(2));
        ReqCadastrarResumoAgendamentoDTO dto = new ReqCadastrarResumoAgendamentoDTO(
                "Resumo da aula",
                List.of(GrupoMuscular.CHEST)
        );
        ReqCadastrarHistoricoAgendamentoDTO historicoDto = criarHistoricoDto();

        when(jpaUserDetailsService.getCurrentUser()).thenReturn(usuarioPersonal);
        when(agendamentoRepository.buscarPorIdEEmailDoUsuario(1L, "personal@email.com"))
                .thenReturn(Optional.of(agendamento));
        when(agendamentoRepository.save(agendamento)).thenReturn(agendamento);
        when(agendamentoMapper.toReqCriarHistoricoAgendamentoDTO(agendamento)).thenReturn(historicoDto);

        agendamentoService.confirmarConclusao(1L, dto);

        verify(agendamentoRepository).save(agendamento);
        verify(historicoAgendamentoService).cadastrar(historicoDto, agendamento);
        verify(resumoAgendamentoService).cadastrar(
                agendamento.getAluno(),
                agendamento.getPersonal(),
                agendamento,
                dto.resumo(),
                dto.grupoMuscular()
        );
        verify(agendamentoEventPublisher).publishAgendamentoConcluidoEvent(agendamento);
    }

    @Test
    @DisplayName("Nao deve cadastrar resumo quando status nao e pendente de conclusao")
    void naoDeveCadastrarResumoQuandoStatusNaoPendente() {
        Agendamento agendamento = criarAgendamentoAprovado(LocalDateTime.now().minusHours(2));
        ReqCadastrarResumoAgendamentoDTO dto = new ReqCadastrarResumoAgendamentoDTO(
                "Resumo da aula",
                List.of(GrupoMuscular.CHEST)
        );

        when(jpaUserDetailsService.getCurrentUser()).thenReturn(usuarioPersonal);
        when(agendamentoRepository.buscarPorIdEEmailDoUsuario(1L, "personal@email.com"))
                .thenReturn(Optional.of(agendamento));

        assertThrows(
                AgendamentoStateException.class,
                () -> agendamentoService.confirmarConclusao(1L, dto)
        );

        verify(resumoAgendamentoService, never()).cadastrar(any(), any(), any(), any(), any());
        verify(agendamentoRepository, never()).save(any());
        verify(historicoAgendamentoService, never()).cadastrar(any(), any());
        verify(agendamentoEventPublisher, never()).publishAgendamentoConcluidoEvent(any());
    }

    @Test
    @DisplayName("Deve calcular métricas de treino concluído e distribuição muscular")
    void deveConsultarMetricasTreinoAluno() {
        Aluno aluno = new Aluno();
        aluno.setId(42L);

        ResumoAgendamento resumo = new ResumoAgendamento();
        resumo.setGrupoMuscular(List.of(
                GrupoMuscular.CHEST,
                GrupoMuscular.TRICEPS,
                GrupoMuscular.SHOULDERS
        ));

        when(jpaUserDetailsService.getCurrentUser()).thenReturn(usuarioPersonal);
        when(alunoService.buscarPorId(42L)).thenReturn(aluno);
        when(agendamentoRepository.countByAlunoIdAndStatusAndPeriodo(
                eq(42L), eq(AgendamentoStatus.CONCLUIDO), any(LocalDateTime.class), any(LocalDateTime.class)
        )).thenReturn(26L);
        when(resumoAgendamentoRepository.findByAlunoIdAndAgendamentoStatusAndPeriodo(
                eq(42L), eq(AgendamentoStatus.CONCLUIDO), any(LocalDateTime.class), any(LocalDateTime.class)
        )).thenReturn(List.of(resumo));

        ResMetricasTreinoAlunoDTO resultado = agendamentoService.consultarMetricasTreinoAluno(42L, 90);

        assertEquals(42L, resultado.alunoId());
        assertEquals(26, resultado.totalTreinosConcluidos());
        assertEquals(2.0, resultado.frequenciaSemanal());
        assertEquals(GrupoMuscular.values().length, resultado.distribuicaoMuscular().size());
        assertEquals(1, resultado.maxTreinosGrupo());
    }

    @Test
    @DisplayName("Deve rejeitar aluno sem autorização e dias fora da faixa")
    void deveValidarPermissaoEDiasDasMetricas() {
        Usuario usuarioAluno = new Usuario();
        usuarioAluno.setRoles(Set.of(Role.ALUNO));
        when(jpaUserDetailsService.getCurrentUser()).thenReturn(usuarioAluno);

        assertThrows(
                NaoAutorizadoException.class,
                () -> agendamentoService.consultarMetricasTreinoAluno(42L, 90)
        );

        when(jpaUserDetailsService.getCurrentUser()).thenReturn(usuarioPersonal);
        assertThrows(
                CustomApiException.class,
                () -> agendamentoService.consultarMetricasTreinoAluno(42L, 366)
        );
    }

    private Agendamento criarAgendamentoPendente(LocalDateTime data) {
        Agendamento agendamento = criarAgendamentoBase(data);
        agendamento.setStatus(AgendamentoStatus.PENDENTE_PERSONAL_CONCLUIR);
        ReflectionTestUtils.setField(agendamento, "agendamentoState", new AgendamentoPendentePersonalConcluir());
        return agendamento;
    }

    private Agendamento criarAgendamentoAprovado(LocalDateTime data) {
        Agendamento agendamento = criarAgendamentoBase(data);
        agendamento.setStatus(AgendamentoStatus.APROVADO);
        return agendamento;
    }

    private Agendamento criarAgendamentoBase(LocalDateTime data) {
        Agendamento agendamento = new Agendamento();
        agendamento.setData(data);
        agendamento.setDataFim(data.plusMinutes(60));
        agendamento.setAluno(new Aluno());
        agendamento.setPersonal(new Personal());
        return agendamento;
    }

    private ReqCadastrarHistoricoAgendamentoDTO criarHistoricoDto() {
        return new ReqCadastrarHistoricoAgendamentoDTO(
                LocalDateTime.now(),
                LocalDateTime.now().plusMinutes(60),
                TipoAula.PRESENCIAL,
                AgendamentoStatus.CONCLUIDO,
                "Descricao",
                new Usuario(),
                new Endereco()
        );
    }
}