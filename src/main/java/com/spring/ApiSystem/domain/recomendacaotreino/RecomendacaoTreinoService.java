package com.spring.ApiSystem.domain.recomendacaotreino;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.spring.ApiSystem.domain.agendamento.Agendamento;
import com.spring.ApiSystem.domain.agendamento.AgendamentoService;
import com.spring.ApiSystem.domain.agendamento.enums.AgendamentoStatus;
import com.spring.ApiSystem.domain.anamnese.AnamneseService;
import com.spring.ApiSystem.domain.anamnese.dto.response.ResBuscarAnamneseDTO;
import com.spring.ApiSystem.domain.exercicio.ExercicioRepository;
import com.spring.ApiSystem.domain.exercicio.dto.ExercicioCandidatoDTO;
import com.spring.ApiSystem.domain.produtoexibicao.enums.TipoAula;
import com.spring.ApiSystem.domain.recomendacaotreino.dto.SelecaoGruposMuscularesDTO;
import com.spring.ApiSystem.domain.recomendacaotreino.exception.PrecisaAgendamentoException;
import com.spring.ApiSystem.domain.recomendacaotreino.exception.RecomendacaoTreinoExistenteException;
import com.spring.ApiSystem.domain.recomendacaotreino.exception.RecomendacaoTreinoIndisponivelException;
import com.spring.ApiSystem.domain.recomendacaotreino.exception.RecomendacaoTreinoInexistenteException;
import com.spring.ApiSystem.domain.recomendacaotreino.exception.StatusAgendamentoInvalido;
import com.spring.ApiSystem.domain.recomendacaotreino.mapper.TreinoLlmMapper;
import com.spring.ApiSystem.domain.resumoagendamento.ResumoAgendamentoService;
import com.spring.ApiSystem.domain.resumoagendamento.dto.res.ResResumoAgendamentoAlunoDTO;
import com.spring.ApiSystem.domain.resumoagendamento.enums.GrupoMuscular;
import com.spring.ApiSystem.shared.dto.PaginaCursor;
import com.spring.ApiSystem.shared.service.AiService;
import jakarta.transaction.Transactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.TransactionException;
import org.springframework.web.client.RestClientException;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class RecomendacaoTreinoService {
    private static final Logger log = LoggerFactory.getLogger(RecomendacaoTreinoService.class);
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final AgendamentoService agendamentoService;
    private final AnamneseService anamneseService;
    private final ResumoAgendamentoService resumoAgendamentoService;
    private final TreinoLlmMapper treinoLlmMapper;
    private final RecomendacaoTreinoRepository recomendacaoTreinoRepository;
    private final ExercicioRepository exercicioRepository;
    private final AiService aiService;

    public RecomendacaoTreinoService(AgendamentoService agendamentoService,
                                     AnamneseService anamneseService,
                                     ResumoAgendamentoService resumoAgendamentoService,
                                     TreinoLlmMapper treinoLlmMapper,
                                     RecomendacaoTreinoRepository recomendacaoTreinoRepository,
                                     ExercicioRepository exercicioRepository,
                                     AiService aiService) {
        this.agendamentoService = agendamentoService;
        this.anamneseService = anamneseService;
        this.resumoAgendamentoService = resumoAgendamentoService;
        this.treinoLlmMapper = treinoLlmMapper;
        this.recomendacaoTreinoRepository = recomendacaoTreinoRepository;
        this.exercicioRepository = exercicioRepository;
        this.aiService = aiService;
    }

    @Transactional
    private String gerarRecomendacaoTreino(Agendamento agendamento) {
        validarStatusAprovado(agendamento);

        Long alunoId = agendamento.getAluno().getId();
        PaginaCursor<ResResumoAgendamentoAlunoDTO> resumoAgendamento = carregarResumoAgendamento(alunoId);

        PromptTemplate promptSelecaoSystem =
                carregarPromptTemplate("prompts/selecao_grupos_musculares_system.st");
        PromptTemplate promptSelecaoUser =
                carregarPromptTemplate("prompts/selecao_grupos_musculares.st");
        PromptTemplate promptSystem = carregarPromptTemplate("prompts/recomendacao_treino_system.st");
        PromptTemplate promptUser = carregarPromptTemplate("prompts/recomendacao_treino.st");

        List<GrupoMuscular> gruposSelecionados = selecionarGruposMusculares(
                agendamento,
                resumoAgendamento,
                promptSelecaoSystem,
                promptSelecaoUser
        );
        TipoAula tipoAula = agendamento.getProdutoContratado()
                .getProdutoExibicao()
                .getTipoAula();
        List<ExercicioCandidatoDTO> exerciciosCandidatos =
                buscarExerciciosCandidatos(tipoAula, gruposSelecionados);
        ResBuscarAnamneseDTO anamneseDto = anamneseService.buscarAnamneseDoAluno(alunoId);
        Prompt promptUserFinal = montarPromptUser(
                promptUser,
                agendamento,
                anamneseDto,
                gruposSelecionados,
                exerciciosCandidatos
        );

        try {
            return aiService.usarLLMTexto(promptSystem, promptUserFinal);
        } catch (TransientAiException | NonTransientAiException
                 | RestClientException | IllegalArgumentException e) {
            log.error(
                    "Falha ao gerar recomendação com IA para agendamento {}",
                    agendamento.getId(),
                    e
            );
            throw new RecomendacaoTreinoIndisponivelException(e);
        }
    }

    private List<GrupoMuscular> selecionarGruposMusculares(
            Agendamento agendamento,
            PaginaCursor<ResResumoAgendamentoAlunoDTO> resumoAgendamento,
            PromptTemplate promptSystem,
            PromptTemplate promptUser
    ) {
        Prompt promptSelecao = montarPromptSelecao(resumoAgendamento, promptUser);

        try {
            String resposta = aiService.usarLLM(promptSystem, promptSelecao);
            SelecaoGruposMuscularesDTO selecao =
                    OBJECT_MAPPER.readValue(resposta, SelecaoGruposMuscularesDTO.class);

            if (selecao == null
                    || selecao.gruposMusculares() == null
                    || selecao.gruposMusculares().isEmpty()
                    || selecao.gruposMusculares().stream().anyMatch(grupo -> grupo == null)) {
                throw new IllegalArgumentException("A IA retornou uma seleção de grupos vazia ou inválida");
            }

            return selecao.gruposMusculares().stream().distinct().toList();
        } catch (JsonProcessingException | TransientAiException | NonTransientAiException
                 | RestClientException | IllegalArgumentException e) {
            log.error(
                    "Falha ao selecionar grupos musculares com IA para agendamento {}",
                    agendamento.getId(),
                    e
            );
            throw new RecomendacaoTreinoIndisponivelException(e);
        }
    }

    private Prompt montarPromptSelecao(
            PaginaCursor<ResResumoAgendamentoAlunoDTO> resumoAgendamento,
            PromptTemplate promptUser
    ) {
        String historico = treinoLlmMapper.formatarHistorico(resumoAgendamento.conteudo());
        String gruposDisponiveis = treinoLlmMapper.formatarGrupos(
                Arrays.asList(GrupoMuscular.values())
        );

        return promptUser.create(Map.of(
                "resumoAgendamentos", historico,
                "gruposMuscularesDisponiveis", gruposDisponiveis
        ));
    }

    public String cadastrarRecomendacaoTreino(Long agendamentoId) {
        try {
            validarRecomendacaoTreinoExistente(agendamentoId);
            Agendamento agendamento = agendamentoService.buscarAgendamentoPorId(agendamentoId);
            String treino = gerarRecomendacaoTreino(agendamento);

            RecomendacaoTreino recomendacaoTreino = new RecomendacaoTreino(
                    null,
                    agendamento,
                    LocalDate.now(),
                    treino
            );

            recomendacaoTreinoRepository.save(recomendacaoTreino);

            return treino;
        } catch (DataAccessException | TransactionException e) {
            log.error(
                    "Falha de acesso a dados ao gerar recomendação para agendamento {}",
                    agendamentoId,
                    e
            );
            throw new RecomendacaoTreinoIndisponivelException(e);
        }
    }

    public String consultarRecomendacaoTreino(Long agendamentoId){
        Optional<RecomendacaoTreino> recomendacaoTreino = recomendacaoTreinoRepository
                .findById(agendamentoId);

        if(recomendacaoTreino.isEmpty()){
            throw new RecomendacaoTreinoInexistenteException(agendamentoId);
        }

        return recomendacaoTreino.get().getTreino();
    }

    // Métodos auxiliares

    private void validarRecomendacaoTreinoExistente(Long recomendacaoTreinoId){
        Optional<RecomendacaoTreino> recomendacaoTreino =
                recomendacaoTreinoRepository.findById(recomendacaoTreinoId);

        if(recomendacaoTreino.isPresent()){
            throw new RecomendacaoTreinoExistenteException();
        }
    }

    private void validarStatusAprovado(Agendamento agendamento) {
        if (agendamento.getStatus() != AgendamentoStatus.APROVADO) {
            throw new StatusAgendamentoInvalido(AgendamentoStatus.APROVADO);
        }
    }

    private PaginaCursor<ResResumoAgendamentoAlunoDTO> carregarResumoAgendamento(
            Long alunoId
    ) {
        PaginaCursor<ResResumoAgendamentoAlunoDTO> resumoAgendamento =
                resumoAgendamentoService.consultarResumoAluno(
                        alunoId, null, 5
                );

        if (resumoAgendamento.conteudo().isEmpty()) {
            throw new PrecisaAgendamentoException();
        }

        return resumoAgendamento;
    }

    List<ExercicioCandidatoDTO> buscarExerciciosCandidatos(
            TipoAula tipoAula,
            List<GrupoMuscular> gruposSelecionados
    ) {
        List<String> muscleNames =
                treinoLlmMapper.normalizarNomesMusculares(gruposSelecionados);

        if (muscleNames.isEmpty()) {
            return List.of();
        }

        return exercicioRepository.buscarCandidatosPorMusculosPrincipais(
                muscleNames,
                tipoAula != TipoAula.PRESENCIAL
        );
    }

    private PromptTemplate carregarPromptTemplate(String caminho) {
        return new PromptTemplate(new ClassPathResource(caminho));
    }

    private Prompt montarPromptUser(
            PromptTemplate promptUser,
            Agendamento agendamento,
            ResBuscarAnamneseDTO anamneseDto,
            List<GrupoMuscular> gruposSelecionados,
            List<ExercicioCandidatoDTO> exerciciosCandidatos
    ) {
        String anamnese = treinoLlmMapper.formatarAnamnese(anamneseDto);

        return promptUser.create(Map.of(
                "tipoAgendamento", agendamento.getProdutoContratado().getProdutoExibicao().getTipoAula(),
                "anamnese", anamnese,
                "gruposMuscularesSelecionados", treinoLlmMapper.formatarGruposTraduzidos(
                        gruposSelecionados
                ),
                "exerciciosCandidatos", treinoLlmMapper.formatarExercicios(
                        exerciciosCandidatos
                )
        ));
    }
}
