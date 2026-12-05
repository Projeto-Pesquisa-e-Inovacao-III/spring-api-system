package com.spring.ApiSystem.domain.recomendacaotreino;

import com.spring.ApiSystem.domain.agendamento.Agendamento;
import com.spring.ApiSystem.domain.agendamento.AgendamentoService;
import com.spring.ApiSystem.domain.agendamento.enums.AgendamentoStatus;
import com.spring.ApiSystem.domain.aluno.Aluno;
import com.spring.ApiSystem.domain.anamnese.AnamneseService;
import com.spring.ApiSystem.domain.anamnese.dto.response.ResBuscarAnamneseDTO;
import com.spring.ApiSystem.domain.anamnese.enums.NivelDeAtividadeEnum;
import com.spring.ApiSystem.domain.exercicio.ExercicioRepository;
import com.spring.ApiSystem.domain.exercicio.dto.ExercicioCandidatoDTO;
import com.spring.ApiSystem.domain.produtocontratado.ProdutoContratado;
import com.spring.ApiSystem.domain.produtoexibicao.ProdutoExibicao;
import com.spring.ApiSystem.domain.produtoexibicao.enums.TipoAula;
import com.spring.ApiSystem.domain.recomendacaotreino.exception.RecomendacaoTreinoExistenteException;
import com.spring.ApiSystem.domain.recomendacaotreino.exception.RecomendacaoTreinoIndisponivelException;
import com.spring.ApiSystem.domain.recomendacaotreino.mapper.TreinoLlmMapper;
import com.spring.ApiSystem.domain.resumoagendamento.ResumoAgendamentoService;
import com.spring.ApiSystem.domain.resumoagendamento.dto.res.ResResumoAgendamentoAlunoDTO;
import com.spring.ApiSystem.domain.resumoagendamento.enums.GrupoMuscular;
import com.spring.ApiSystem.shared.dto.PaginaCursor;
import com.spring.ApiSystem.shared.handler.GlobalExceptionHandler;
import com.spring.ApiSystem.shared.service.AiService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RecomendacaoTreinoServiceTest {

    @Mock
    private AgendamentoService agendamentoService;

    @Mock
    private AnamneseService anamneseService;

    @Mock
    private ResumoAgendamentoService resumoAgendamentoService;

    @Mock
    private RecomendacaoTreinoRepository recomendacaoTreinoRepository;

    @Mock
    private ExercicioRepository exercicioRepository;

    @Mock
    private AiService aiService;

    @Spy
    private TreinoLlmMapper treinoLlmMapper = new TreinoLlmMapper();

    @InjectMocks
    private RecomendacaoTreinoService recomendacaoTreinoService;

    @Test
    void buscaCandidatosApenasParaGruposSelecionadosPelaIa() {
        ExercicioCandidatoDTO candidato = new ExercicioCandidatoDTO(
                "Agachamento",
                "quadriceps",
                "body weight"
        );
        when(exercicioRepository.buscarCandidatosPorMusculosPrincipais(
                argThat(musculos -> musculos.equals(List.of("chest"))),
                eq(false)
        )).thenReturn(List.of(candidato));

        List<ExercicioCandidatoDTO> resultado =
                recomendacaoTreinoService.buscarExerciciosCandidatos(
                        TipoAula.PRESENCIAL,
                        List.of(GrupoMuscular.CHEST)
                );

        assertEquals(List.of(candidato), resultado);
        verify(exercicioRepository).buscarCandidatosPorMusculosPrincipais(
                List.of("chest"),
                false
        );
    }

    @Test
    void limitaApenasEquipamentoParaAulasResidenciaisOuFuncionais() {
        when(exercicioRepository.buscarCandidatosPorMusculosPrincipais(
                anyList(),
                eq(true)
        )).thenReturn(List.of(new ExercicioCandidatoDTO(
                "Flexão",
                "chest",
                "body weight"
        )));

        recomendacaoTreinoService.buscarExerciciosCandidatos(
                TipoAula.RESIDENCIAL,
                List.of(GrupoMuscular.CHEST)
        );

        verify(exercicioRepository).buscarCandidatosPorMusculosPrincipais(
                anyList(),
                eq(true)
        );
    }

    @Test
    void retornaListaVaziaQuandoNaoHaCandidatosNoCatalogo() {
        when(exercicioRepository.buscarCandidatosPorMusculosPrincipais(
                anyList(),
                eq(true)
        )).thenReturn(List.of());

        List<ExercicioCandidatoDTO> resultado =
                recomendacaoTreinoService.buscarExerciciosCandidatos(
                        TipoAula.FUNCIONAL,
                        List.of(GrupoMuscular.CHEST)
        );

        assertEquals(List.of(), resultado);
    }

    @Test
    void naoConsultaCatalogoQuandoSelecaoEstaVazia() {
        List<ExercicioCandidatoDTO> resultado =
                recomendacaoTreinoService.buscarExerciciosCandidatos(
                        TipoAula.PRESENCIAL,
                List.of()
        );

        assertEquals(List.of(), resultado);
        verifyNoInteractions(exercicioRepository);
    }

    @Test
    void transformaFalhaDaIaEmIndisponibilidadeDeServico() {
        TransientAiException causa = new TransientAiException("provider error");
        configurarFluxoSemCandidatos();
        selecionarGrupos("BICEPS");
        configurarCatalogoVazio();
        configurarAnamnese();
        when(aiService.usarLLMTexto(
                org.mockito.ArgumentMatchers.any(PromptTemplate.class),
                org.mockito.ArgumentMatchers.any(Prompt.class)
        )).thenThrow(causa);

        RecomendacaoTreinoIndisponivelException erro = assertThrows(
                RecomendacaoTreinoIndisponivelException.class,
                () -> recomendacaoTreinoService.cadastrarRecomendacaoTreino(10L)
        );

        assertEquals("Este serviço não está disponível no momento", erro.getMessage());
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, erro.getStatus());
        assertEquals(causa, erro.getCause());
    }

    @Test
    void usaIAQuandoCatalogoNaoRetornaExercicios() {
        configurarFluxoSemCandidatos();
        selecionarGrupos("BICEPS");
        configurarCatalogoVazio();
        configurarAnamnese();
        when(aiService.usarLLMTexto(
                org.mockito.ArgumentMatchers.any(PromptTemplate.class),
                org.mockito.ArgumentMatchers.any(Prompt.class)
        )).thenReturn("Recomendação gerada");

        String resultado = recomendacaoTreinoService.cadastrarRecomendacaoTreino(10L);

        assertEquals("Recomendação gerada", resultado);
        var ordem = inOrder(aiService, exercicioRepository);
        ordem.verify(aiService).usarLLM(
                org.mockito.ArgumentMatchers.any(PromptTemplate.class),
                org.mockito.ArgumentMatchers.any(Prompt.class)
        );
        ordem.verify(exercicioRepository).buscarCandidatosPorMusculosPrincipais(
                List.of("biceps"),
                false
        );
        ordem.verify(aiService).usarLLMTexto(
                org.mockito.ArgumentMatchers.any(PromptTemplate.class),
                org.mockito.ArgumentMatchers.any(Prompt.class)
        );
        verify(aiService).usarLLM(
                org.mockito.ArgumentMatchers.argThat(systemPrompt ->
                        systemPrompt.getTemplate().contains("Selecione os grupos")),
                org.mockito.ArgumentMatchers.argThat(prompt ->
                        prompt.getContents().contains("Resumo do treino: Resumo")
                                && prompt.getContents().contains("Grupos musculares: CHEST")
                                && !prompt.getContents().contains("Anamnese")
                                && !prompt.getContents().contains("Tipo de Agendamento"))
        );
        verify(aiService).usarLLMTexto(
                org.mockito.ArgumentMatchers.argThat(systemPrompt ->
                        systemPrompt.getTemplate().contains(
                                "somente quando nenhum dos candidatos listados for adequado")),
                org.mockito.ArgumentMatchers.argThat(prompt ->
                        prompt.getContents().contains("Nenhum exercício disponível.")
                                && prompt.getContents().contains("PRESENCIAL")
                                && prompt.getContents().contains("Objetivo principal: Condicionamento")
                                && !prompt.getContents().contains(
                                        "Histórico de agendamentos anteriores:"
                                )
                                && !prompt.getContents().contains(
                                        "Todos os grupos musculares disponíveis:"
                                )
                                && prompt.getContents().contains(
                                        "Grupos musculares selecionados para este treino:"
                                )
                                && prompt.getContents().contains("Bíceps"))
        );
        verify(recomendacaoTreinoRepository).save(
                org.mockito.ArgumentMatchers.any(RecomendacaoTreino.class)
        );
    }

    @Test
    void trataSelecaoDeGruposVaziaComoIndisponibilidade() {
        configurarFluxoSemCandidatos();
        when(aiService.usarLLM(
                org.mockito.ArgumentMatchers.any(PromptTemplate.class),
                org.mockito.ArgumentMatchers.any(Prompt.class)
        )).thenReturn("{\"gruposMusculares\":[]}");

        RecomendacaoTreinoIndisponivelException erro = assertThrows(
                RecomendacaoTreinoIndisponivelException.class,
                () -> recomendacaoTreinoService.cadastrarRecomendacaoTreino(10L)
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, erro.getStatus());
        verifyNoInteractions(exercicioRepository);
    }

    @Test
    void trataGrupoForaDoEnumComoIndisponibilidade() {
        configurarFluxoSemCandidatos();
        when(aiService.usarLLM(
                org.mockito.ArgumentMatchers.any(PromptTemplate.class),
                org.mockito.ArgumentMatchers.any(Prompt.class)
        )).thenReturn("{\"gruposMusculares\":[\"UNKNOWN\"]}");

        RecomendacaoTreinoIndisponivelException erro = assertThrows(
                RecomendacaoTreinoIndisponivelException.class,
                () -> recomendacaoTreinoService.cadastrarRecomendacaoTreino(10L)
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, erro.getStatus());
        verifyNoInteractions(exercicioRepository);
    }

    @Test
    void handlerRetornaStatusETextoGenericoDeIndisponibilidade() {
        RecomendacaoTreinoIndisponivelException erro =
                new RecomendacaoTreinoIndisponivelException(
                        new IllegalStateException("detalhe interno")
                );

        var response = new GlobalExceptionHandler().handleCustomApiException(erro);

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, response.getStatusCode());
        assertEquals(
                "Este serviço não está disponível no momento",
                response.getBody().mensagem()
        );
    }

    @Test
    void transformaFalhaDeAcessoADadosEmIndisponibilidadeDeServico() {
        DataAccessResourceFailureException causa =
                new DataAccessResourceFailureException("database failure");
        when(recomendacaoTreinoRepository.findById(10L)).thenThrow(causa);

        RecomendacaoTreinoIndisponivelException erro = assertThrows(
                RecomendacaoTreinoIndisponivelException.class,
                () -> recomendacaoTreinoService.cadastrarRecomendacaoTreino(10L)
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, erro.getStatus());
        assertEquals("Este serviço não está disponível no momento", erro.getMessage());
        assertEquals(causa, erro.getCause());
    }

    @Test
    void transformaFalhaAoPersistirEmIndisponibilidadeDeServico() {
        DataAccessResourceFailureException causa =
                new DataAccessResourceFailureException("database failure");
        configurarFluxoSemCandidatos();
        selecionarGrupos("BICEPS");
        configurarCatalogoVazio();
        configurarAnamnese();
        when(aiService.usarLLMTexto(
                org.mockito.ArgumentMatchers.any(PromptTemplate.class),
                org.mockito.ArgumentMatchers.any(Prompt.class)
        )).thenReturn("Recomendação gerada");
        when(recomendacaoTreinoRepository.save(
                org.mockito.ArgumentMatchers.any(RecomendacaoTreino.class)
        )).thenThrow(causa);

        RecomendacaoTreinoIndisponivelException erro = assertThrows(
                RecomendacaoTreinoIndisponivelException.class,
                () -> recomendacaoTreinoService.cadastrarRecomendacaoTreino(10L)
        );

        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, erro.getStatus());
        assertEquals(causa, erro.getCause());
    }

    @Test
    void preservaErroDeDominioDeRecomendacaoExistente() {
        when(recomendacaoTreinoRepository.findById(10L))
                .thenReturn(Optional.of(new RecomendacaoTreino()));

        assertThrows(
                RecomendacaoTreinoExistenteException.class,
                () -> recomendacaoTreinoService.cadastrarRecomendacaoTreino(10L)
        );
    }

    private void configurarFluxoSemCandidatos() {
        when(aiService.carregarPromptTemplate(anyString())).thenAnswer(invocation ->
                new PromptTemplate(new ClassPathResource(invocation.getArgument(0)))
        );
        when(recomendacaoTreinoRepository.findById(10L)).thenReturn(Optional.empty());
        when(agendamentoService.buscarAgendamentoPorId(10L))
                .thenReturn(agendamentoAprovado());
        when(resumoAgendamentoService.consultarResumoAluno(1L, null, 5))
                .thenReturn(new PaginaCursor<>(
                        List.of(
                                new ResResumoAgendamentoAlunoDTO(
                                        "Aluno",
                                        "Personal",
                                        java.time.LocalDateTime.now(),
                                        "Resumo recente",
                                        List.of(GrupoMuscular.CHEST)
                                ),
                                new ResResumoAgendamentoAlunoDTO(
                                        "Aluno",
                                        "Personal",
                                        java.time.LocalDateTime.now().minusDays(7),
                                        "Resumo anterior",
                                        List.of(GrupoMuscular.GLUTES)
                                )
                        ),
                        null
                ));
    }

    private void configurarCatalogoVazio() {
        when(exercicioRepository.buscarCandidatosPorMusculosPrincipais(anyList(), eq(false)))
                .thenReturn(List.of());
    }

    private void configurarAnamnese() {
        when(anamneseService.buscarAnamneseDoAluno(1L)).thenReturn(anamnese());
    }

    private void selecionarGrupos(String... grupos) {
        String gruposJson = java.util.Arrays.stream(grupos)
                .map(grupo -> "\"" + grupo + "\"")
                .collect(java.util.stream.Collectors.joining(","));
        when(aiService.usarLLM(
                org.mockito.ArgumentMatchers.any(PromptTemplate.class),
                org.mockito.ArgumentMatchers.any(Prompt.class)
        )).thenReturn("{\"gruposMusculares\":[" + gruposJson + "]}");
    }

    private ResBuscarAnamneseDTO anamnese() {
        return new ResBuscarAnamneseDTO(
                170.0,
                70.0,
                "Condicionamento",
                "Ativa",
                List.of(),
                NivelDeAtividadeEnum.ATIVO,
                "Sem observações"
        );
    }

    private Agendamento agendamentoAprovado() {
        Aluno aluno = new Aluno();
        aluno.setId(1L);

        ProdutoExibicao produtoExibicao = new ProdutoExibicao();
        produtoExibicao.setTipoAula(TipoAula.PRESENCIAL);

        ProdutoContratado produtoContratado = new ProdutoContratado();
        produtoContratado.setProdutoExibicao(produtoExibicao);

        Agendamento agendamento = new Agendamento();
        agendamento.setId(10L);
        agendamento.setAluno(aluno);
        agendamento.setProdutoContratado(produtoContratado);
        agendamento.setStatus(AgendamentoStatus.APROVADO);
        return agendamento;
    }
}
