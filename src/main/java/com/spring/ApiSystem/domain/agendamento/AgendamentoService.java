package com.spring.ApiSystem.domain.agendamento;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.spring.ApiSystem.domain.agendamento.dto.request.*;
import com.spring.ApiSystem.domain.agendamento.dto.response.ResAgendamentoByDayOfWeekDto;
import com.spring.ApiSystem.domain.agendamento.dto.response.ResCriarAgendamentoDTO;
import com.spring.ApiSystem.domain.agendamento.dto.response.ResDadoExtraidoDTO;
import com.spring.ApiSystem.domain.agendamento.dto.response.ResListarConsultoriasRealizadasDTO;
import com.spring.ApiSystem.domain.agendamento.dto.response.ResDistribuicaoMuscularItemDTO;
import com.spring.ApiSystem.domain.agendamento.dto.response.ResMetricasTreinoAlunoDTO;
import com.spring.ApiSystem.domain.agendamento.dto.response.calendario.AgendamentoCalendarioResponse;
import com.spring.ApiSystem.domain.agendamento.dto.response.detalhes.AgendamentoDetalheResponse;
import com.spring.ApiSystem.domain.agendamento.dto.response.overview.AgendamentoOverviewResponse;
import com.spring.ApiSystem.domain.agendamento.dto.response.solicitacao.AgendamentoSolicitacaoResponse;
import com.spring.ApiSystem.domain.agendamento.enums.AgendamentoStatus;
import com.spring.ApiSystem.domain.agendamento.events.AgendamentoEventPublisher;
import com.spring.ApiSystem.domain.agendamento.exception.*;
import com.spring.ApiSystem.domain.agendamento.exception.ai.AgendamentoIAErradoException;
import com.spring.ApiSystem.domain.agendamento.exception.ai.AgendamentoVazioException;
import com.spring.ApiSystem.domain.agendamento.mapper.AgendamentoMapper;
import com.spring.ApiSystem.domain.aluno.Aluno;
import com.spring.ApiSystem.domain.aluno.AlunoService;
import com.spring.ApiSystem.domain.endereco.EnderecoService;
import com.spring.ApiSystem.domain.endereco.dto.response.ResCadastrarEnderecoDTO;
import com.spring.ApiSystem.domain.endereco.dto.response.ResListarEnderecoDTO;
import com.spring.ApiSystem.domain.historicoagendamento.HistoricoAgendamentoService;
import com.spring.ApiSystem.domain.personal.Personal;
import com.spring.ApiSystem.domain.personal.PersonalService;
import com.spring.ApiSystem.domain.produtocontratado.ProdutoContratadoService;
import com.spring.ApiSystem.domain.produtocontratado.dto.response.ResProdutoContratadoDto;
import com.spring.ApiSystem.domain.produtoexibicao.ProdutoExibicao;
import com.spring.ApiSystem.domain.produtoexibicao.ProdutoExibicaoService;
import com.spring.ApiSystem.domain.produtoexibicao.enums.TipoAula;
import com.spring.ApiSystem.domain.resumoagendamento.ResumoAgendamentoService;
import com.spring.ApiSystem.domain.resumoagendamento.ResumoAgendamento;
import com.spring.ApiSystem.domain.resumoagendamento.ResumoAgendamentoRepository;
import com.spring.ApiSystem.domain.resumoagendamento.dto.req.ReqCadastrarResumoAgendamentoDTO;
import com.spring.ApiSystem.domain.resumoagendamento.dto.res.ResResumoDTO;
import com.spring.ApiSystem.domain.resumoagendamento.enums.GrupoMuscular;
import com.spring.ApiSystem.domain.usuario.enums.Role;
import com.spring.ApiSystem.domain.usuario.Usuario;
import com.spring.ApiSystem.domain.usuario.exception.AlunoTemAcessoApenasException;
import com.spring.ApiSystem.domain.usuario.exception.PersonalTemAcessoApenasException;
import com.spring.ApiSystem.domain.usuario.exception.UsuarioNaoEncontradoException;
import com.spring.ApiSystem.domain.usuario.exception.NaoAutorizadoException;
import com.spring.ApiSystem.domain.usuario.security.JpaUserDetailsService;
import com.spring.ApiSystem.shared.enums.DiaSemana;
import com.spring.ApiSystem.shared.exception.DateEndAfterBeginException;
import com.spring.ApiSystem.shared.exception.DateBeginAndEndNecessaryException;
import com.spring.ApiSystem.shared.service.AiService;
import com.spring.ApiSystem.shared.exception.CustomApiException;
import org.springframework.http.HttpStatus;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Optional;
import java.util.Map;
import java.util.Comparator;

@Service
public class AgendamentoService {

    private static final long HORAS_ANTECEDENCIA_MINIMA = 24;
    private static final ObjectMapper OBJECT_MAPPER = JsonMapper.builder()
            .addModule(new JavaTimeModule())
            .build();

    private final AgendamentoRepository agendamentoRepository;
    private final PersonalService personalService;
    private final ProdutoContratadoService produtoContratadoService;
    private final AlunoService alunoService;
    private final EnderecoService enderecoService;
    private final ResumoAgendamentoService resumoAgendamentoService;
    private final ResumoAgendamentoRepository resumoAgendamentoRepository;
    private final AgendamentoMapper agendamentoMapper;
    private final HistoricoAgendamentoService historicoAgendamentoService;
    private final JpaUserDetailsService jpaUserDetailsService;
    private final AgendamentoEventPublisher agendamentoEventPublisher;
    private final ProdutoExibicaoService produtoExibicaoService;
    private final AiService aiService;

    public AgendamentoService(
            AgendamentoRepository agendamentoRepository,
            PersonalService personalService,
            ProdutoContratadoService produtoContratadoService,
            AlunoService alunoService,
            EnderecoService enderecoService,
            ResumoAgendamentoService resumoAgendamentoService,
            AgendamentoMapper agendamentoMapper,
            HistoricoAgendamentoService historicoAgendamentoService,
            JpaUserDetailsService jpaUserDetailsService,
            AiService aiService,
            AgendamentoEventPublisher agendamentoEventPublisher,
            ProdutoExibicaoService produtoExibicaoService,
            ResumoAgendamentoRepository resumoAgendamentoRepository) {
        this.agendamentoRepository = agendamentoRepository;
        this.personalService = personalService;
        this.produtoContratadoService = produtoContratadoService;
        this.alunoService = alunoService;
        this.enderecoService = enderecoService;
        this.agendamentoMapper = agendamentoMapper;
        this.historicoAgendamentoService = historicoAgendamentoService;
        this.jpaUserDetailsService = jpaUserDetailsService;
        this.agendamentoEventPublisher = agendamentoEventPublisher;
        this.resumoAgendamentoService = resumoAgendamentoService;
        this.produtoExibicaoService = produtoExibicaoService;
        this.aiService = aiService;
        this.resumoAgendamentoRepository = resumoAgendamentoRepository;
    }

    public ResDadoExtraidoDTO gerarDadosAgendamento(String textoAgendamento){
        if (textoAgendamento == null || textoAgendamento.isBlank()) {
            throw new AgendamentoVazioException();
        }

        Usuario usuario = obterUsuarioAutenticado();
        validarSeUsuarioDoTipoAluno(usuario);

        List<ResListarEnderecoDTO> listaEndereco = enderecoService.listarEnderecos();
        PromptTemplate promptSystem = aiService.carregarPromptTemplate("prompts/extracao_dados_agendamento.st");
        LocalDateTime dataHoraAtual = LocalDateTime.now();

        PromptTemplate promptUsuario = PromptTemplate.builder()
                .template("Mensagem do aluno: {textoAgendamento}\n\n" +
                        "Endereços disponíveis: {listaEndereco}\n\n" +
                        "Data e hora atual: {dataHoraAtual}")
                .build();

        Prompt inputs = promptUsuario.create(
                Map.of("textoAgendamento", textoAgendamento,
                        "listaEndereco", listaEndereco,
                        "dataHoraAtual", dataHoraAtual)
        );

        String respostaIA = aiService.usarLLM(promptSystem, inputs);

        return validarRespostaExtracao(respostaIA);
    }

    private static final String CAMPO_ERRO = "erro";

    private ResDadoExtraidoDTO validarRespostaExtracao(String respostaIA) {
        try {
            JsonNode jsonResposta = OBJECT_MAPPER.readTree(respostaIA);

            if (jsonResposta.hasNonNull(CAMPO_ERRO)) {
                throw new AgendamentoIAErradoException(jsonResposta.get(CAMPO_ERRO).asText());
            }

            return OBJECT_MAPPER.treeToValue(jsonResposta, ResDadoExtraidoDTO.class);
        } catch (JsonProcessingException e) {
            throw new RuntimeException(e);
        }
    }

    @Transactional
    public ResCriarAgendamentoDTO criarAgendamento(ReqCadastrarAgendamentoDTO criarAgendamentoDTO) {
        personalService.validateDisponibilidade(
                criarAgendamentoDTO.personalId(),
                DiaSemana.fromDayOfWeek(criarAgendamentoDTO.data().getDayOfWeek())
        );

        validarAntecedenciaDeHorarioMarcado(criarAgendamentoDTO.data());
        LocalDateTime dataFim = calcularHorarioDeAulaPorTipoAula(
                criarAgendamentoDTO.data(),
                criarAgendamentoDTO.tipoAulaProdutoContratado()
        );

        Usuario usuario = obterUsuarioAutenticado();
        validarSeUsuarioDoTipoAluno(usuario);

        Long produtoContratadoId = produtoContratadoService.decrementar(
                usuario.getId(),
                criarAgendamentoDTO.tipoAulaProdutoContratado()
        );

        existeAgendamentoNesteIntervalodeDeDataEHora(
                usuario.getId(),
                criarAgendamentoDTO.personalId(),
                criarAgendamentoDTO.data(),
                dataFim
        );


        ResCadastrarEnderecoDTO enderecoSalvo = enderecoService.cadastrarEndereco(
                criarAgendamentoDTO.novoEndereco(),
                usuario.getEmail(),
                false
        );

        Agendamento agendamento = agendamentoMapper.toEntity(criarAgendamentoDTO);
        agendamento.setEndereco(enderecoService.buscarPorId(enderecoSalvo.id()));
        agendamento.setAluno(alunoService.buscarPorId(usuario.getId()));
        agendamento.setPersonal(personalService.buscarPorId(criarAgendamentoDTO.personalId()));
        agendamento.setDescricao(criarAgendamentoDTO.descricao());
        agendamento.setProdutoContratado(produtoContratadoService.buscarPorId(produtoContratadoId));
        agendamento.setDataFim(dataFim);

        DiaSemana dayOfWeek = DiaSemana.fromDayOfWeek(agendamento.getData().getDayOfWeek());
        agendamento.setDiaSemana(dayOfWeek);

        Agendamento agendamentoSalvo = agendamentoRepository.save(agendamento);
        historicoAgendamentoService.cadastrar(
                agendamentoMapper.toReqCriarHistoricoAgendamentoDTO(agendamentoSalvo),
                agendamentoSalvo
        );

        agendamentoEventPublisher.publishAgendamentoCreatedEvent(agendamentoSalvo);

        return agendamentoMapper.toResCriarAgendamentoDTO(agendamentoSalvo);
    }

    @Transactional
    public ResCriarAgendamentoDTO criaAgendamentoExperimental(ReqCadastrarAgendamentoDTO criarAgendamentoDTO, Aluno alunoInput) {
        Personal usuario = jpaUserDetailsService.getCurrentPersonal();
        Aluno aluno = alunoService.buscarPorId(alunoInput.getId());
        Personal personal = personalService.buscarPorId(criarAgendamentoDTO.personalId());

        personalService.validateDisponibilidade(
                personal.getId(),
                DiaSemana.fromDayOfWeek(criarAgendamentoDTO.data().getDayOfWeek())
        );

        validarAntecedenciaDeHorarioMarcado(criarAgendamentoDTO.data());
        LocalDateTime dataFim = calcularHorarioDeAulaPorTipoAula(
                criarAgendamentoDTO.data(),
                criarAgendamentoDTO.tipoAulaProdutoContratado()
        );

        existeAgendamentoNesteIntervalodeDeDataEHora(
                aluno.getId(),
                personal.getId(),
                criarAgendamentoDTO.data(),
                dataFim
        );

        Optional<ProdutoExibicao> produtoExibicao = produtoExibicaoService.buscarProdutoExibicaoPeloTipoDeAula(criarAgendamentoDTO.tipoAulaProdutoContratado());

        ResProdutoContratadoDto produtoContratado = produtoContratadoService.criarProdutoContratadoPeloIdAluno(
                produtoExibicao.get().getId(),
                aluno.getId()
        );

        ResCadastrarEnderecoDTO enderecoSalvo = enderecoService.cadastrarEndereco(
                criarAgendamentoDTO.novoEndereco(),
                aluno.getUsuario(),
                false
        );

        Agendamento agendamento = agendamentoMapper.toEntity(criarAgendamentoDTO);
        agendamento.setProdutoContratado(produtoContratadoService.buscarPorId(produtoContratado.id()));
        agendamento.setAluno(null);
        agendamento.setEndereco(enderecoService.buscarPorId(enderecoSalvo.id()));
        agendamento.setPersonal(personal);
        agendamento.setDescricao(criarAgendamentoDTO.descricao());
        agendamento.setDataFim(dataFim);

        agendamento.setAluno(aluno);

        DiaSemana dayOfWeek = DiaSemana.fromDayOfWeek(agendamento.getData().getDayOfWeek());
        agendamento.setDiaSemana(dayOfWeek);

        Agendamento agendamentoSalvo = agendamentoRepository.save(agendamento);
        historicoAgendamentoService.cadastrar(
                agendamentoMapper.toReqCriarHistoricoAgendamentoDTO(agendamentoSalvo),
                agendamentoSalvo
        );

        produtoContratadoService.zerarSaldoProdutoContratado(produtoContratado.id());
        agendamentoEventPublisher.publishAgendamentoCreatedEvent(agendamentoSalvo);

        return agendamentoMapper.toResCriarAgendamentoDTO(agendamentoSalvo);
    }


    @Transactional
    public void reagendamento(ReqReagendarAgendamentoDTO editarAgendamentoDTO) {
        Usuario usuario = obterUsuarioAutenticado();

        validarSeAgendamentoPertenceAoUsuario(editarAgendamentoDTO.idAgendamento(), usuario.getEmail());
        validarAntecedenciaDeHorarioMarcado(editarAgendamentoDTO.data());

        Agendamento agendamento = buscarAgendamentoPorId(editarAgendamentoDTO.idAgendamento());

        personalService.validateDisponibilidade(
                agendamento.getPersonal().getId(),
                DiaSemana.fromDayOfWeek(agendamento.getDiaSemana().getDayOfWeek())
        );

        LocalDateTime dataFim = calcularHorarioDeAulaPorTipoAula(
                editarAgendamentoDTO.data(),
                agendamento.getProdutoContratado().getProdutoExibicao().getTipoAula()
        );

        existeAgendamentoNesteIntervalodeDeDataEHoraExcluindoAgendamento(
                agendamento.getAluno().getId(),
                agendamento.getPersonal().getId(),
                editarAgendamentoDTO.data(),
                dataFim,
                agendamento.getId()
        );

        agendamento.setData(editarAgendamentoDTO.data());
        agendamento.setDataFim(dataFim);
        agendamento.setDescricao(editarAgendamentoDTO.descricao());
        DiaSemana dayOfWeek = DiaSemana.fromDayOfWeek(agendamento.getData().getDayOfWeek());
        agendamento.setDiaSemana(dayOfWeek);

        if (usuario.isAluno()) {
            agendamento.pendentePersonalAprovacao();
        } else if (usuario.isPersonal()) {
            agendamento.pendenteClienteAprovacao();
        }

        if (usuario.isAluno()) {
            if (editarAgendamentoDTO.endereco() != null) {
                ResCadastrarEnderecoDTO enderecoSalvo = enderecoService.cadastrarEndereco(
                        editarAgendamentoDTO.endereco(),
                        agendamento.getAluno().getEmail(),
                        false
                );
                agendamento.setEndereco(enderecoService.buscarPorId(enderecoSalvo.id()));
            }
        } else if (usuario.isPersonal() && editarAgendamentoDTO.endereco() != null) {
            throw new AgendamentoPersonalNaoPodeAlterarEnderecoException();
        }

        Agendamento agendamentoSalvo = agendamentoRepository.save(agendamento);

        historicoAgendamentoService.cadastrar(
                agendamentoMapper.toReqCriarHistoricoAgendamentoDTO(agendamentoSalvo),
                agendamentoSalvo
        );

        agendamentoEventPublisher.publishReagendamentoSolicitacaoEvent(agendamento, usuario);
    }

    @Transactional
    public void aprovarAgendamento(Long agendamentoId) {
        Usuario usuario = obterUsuarioAutenticado();
        Agendamento agendamento = validarSeAgendamentoPertenceAoUsuario(agendamentoId, usuario.getEmail());

        validarStatusParaAprovacao(agendamento, usuario);

        agendamento.aprovado();
        Agendamento agendamentoSalvo = agendamentoRepository.save(agendamento);

        historicoAgendamentoService.cadastrar(
                agendamentoMapper.toReqCriarHistoricoAgendamentoDTO(agendamentoSalvo),
                agendamentoSalvo
        );

        agendamentoEventPublisher.publishAgendamentoAprovadoEvent(agendamentoSalvo, usuario);
    }

    @Transactional
    public void cancelarAgendamento(Long agendamentoId) {
        Usuario usuario = obterUsuarioAutenticado();
        Agendamento agendamento = validarSeAgendamentoPertenceAoUsuario(agendamentoId, usuario.getEmail());

        try {
            validarAntecedenciaDeHorarioMarcado(agendamento.getData());
        } catch (AgendamentoComAtencedenciaException e) {
            throw new AgendamentoCanceladoComAtencedenciaExeception();
        }

        if (usuario.isAluno()) {
            agendamento.canceladoCliente();
        } else if (usuario.isPersonal()) {
            agendamento.canceladoPersonal();
        }

        produtoContratadoService.incrementar(agendamento.getId());

        Agendamento agendamentoSalvo = agendamentoRepository.save(agendamento);

        historicoAgendamentoService.cadastrar(
                agendamentoMapper.toReqCriarHistoricoAgendamentoDTO(agendamentoSalvo),
                agendamentoSalvo
        );

        agendamentoEventPublisher.publishAgendamentoCanceladoEvent(agendamento, usuario);
    }

    @Transactional
    public void confirmarConclusao(Long agendamentoId, ReqCadastrarResumoAgendamentoDTO dto) {
        Usuario usuario = obterUsuarioAutenticado();
        Agendamento agendamento = validarSeAgendamentoPertenceAoUsuario(agendamentoId, usuario.getEmail());

        if (agendamento.getData().isAfter(LocalDateTime.now())) {
            throw new AgendamentoNaoPodeSerConcluidoException();
        }

        if (usuario.isNotRole(Role.PERSONAL)) {
            throw new PersonalTemAcessoApenasException();
        }

        if (agendamento.getStatus() != AgendamentoStatus.PENDENTE_PERSONAL_CONCLUIR) {
            throw new AgendamentoStateException("O agendamento precisa estar como pendente para o personal concluir");
        }

        agendamento.concluido();
        Agendamento agendamentoSalvo = agendamentoRepository.save(agendamento);

        historicoAgendamentoService.cadastrar(
                agendamentoMapper.toReqCriarHistoricoAgendamentoDTO(agendamentoSalvo),
                agendamentoSalvo
        );

        resumoAgendamentoService.cadastrar(
                agendamento.getAluno(), agendamento.getPersonal(), agendamento,
                dto.resumo(), dto.grupoMuscular()
        );

        agendamentoEventPublisher.publishAgendamentoConcluidoEvent(agendamento);
    }

    @Transactional
    public void registrarAusencia(ReqRegistrarAusenciaAgendamento reqAgendamento) {
        Usuario usuario = obterUsuarioAutenticado();
        Agendamento agendamento = validarSeAgendamentoPertenceAoUsuario(reqAgendamento.idAgendamento(), usuario.getEmail());

        if (agendamento.getData().isAfter(LocalDateTime.now())) {
            throw new AgendamentoNaoPodeRegistrarAusenciaException();
        }

        if (usuario.isNotRole(Role.PERSONAL)) {
            throw new PersonalTemAcessoApenasException();
        }

        if (reqAgendamento.tipoUsuario().equals(Role.PERSONAL)) {
            produtoContratadoService.incrementar(agendamento.getId());
            agendamento.ausenciaPersonal();
            agendamentoEventPublisher.AusenciaRegistradaPersonalEvent(agendamento);
        } else if (reqAgendamento.tipoUsuario().equals(Role.ALUNO)) {
            if (reqAgendamento.descricaoCancelamento() != null) {
                agendamento.ausenciaCliente();
                agendamento.setDescricao(reqAgendamento.descricaoCancelamento());
                produtoContratadoService.incrementar(agendamento.getId());
                agendamentoEventPublisher.AusenciaRegistradaAlunoJustificadoEvent(agendamento);
            } else {
                agendamento.ausenciaCliente();
                agendamentoEventPublisher.AusenciaRegistradaAlunoEvent(agendamento);
            }
        }

        Agendamento agendamentoSalvo = agendamentoRepository.save(agendamento);

        historicoAgendamentoService.cadastrar(
                agendamentoMapper.toReqCriarHistoricoAgendamentoDTO(agendamentoSalvo),
                agendamentoSalvo
        );
    }

    @Transactional(readOnly = true)
    public List<AgendamentoOverviewResponse> buscarAgendamentosPorUsuario() {
        Usuario usuario = obterUsuarioAutenticado();

        if (usuario.isAluno()) {
            List<Agendamento> agendamentos =
                    agendamentoRepository.buscarAgendamentosMaisProximosPorAluno(usuario.getId());

            return agendamentoMapper.toResAgendamentoAlunoOverviewDTOList(agendamentos)
                    .stream()
                    .map(dto -> (AgendamentoOverviewResponse) dto)
                    .toList();
        } else if (usuario.isPersonal()) {
            List<Agendamento> agendamentos =
                    agendamentoRepository.buscarAgendamentosMaisProximosPorPersonal(usuario.getId());

            return agendamentoMapper.toResAgendamentoPersonalOverviewDTOList(agendamentos)
                    .stream()
                    .map(dto -> (AgendamentoOverviewResponse) dto)
                    .toList();
        }

        throw new UsuarioNaoEncontradoException();
    }

    @Transactional(readOnly = true)
    public Page<AgendamentoSolicitacaoResponse> buscarSolicitacaoPorTipoUsuarios(
            ReqGetAgendamentoDto dto,
            Pageable pageable
    ) {
        Usuario usuario = obterUsuarioAutenticado();

        if (usuario.isAluno()) {
            Page<Agendamento> agendamentosPage =
                    agendamentoRepository.findByAlunoIdOrderByDataDesc(
                                    usuario.getId(),
                                    dto.nome(),
                                    dto.getStatusEnum(),
                                    dto.getTipoAgendamentoEnum(),
                                    dto.dataInic(),
                                    dto.dataFim(),
                                    pageable
                            );

            return agendamentosPage.map(
                    agendamento -> agendamentoMapper.toResBuscarSolicitacaoPorAluno(
                                    agendamento,
                                    agendamento.getPersonal().getTelefones().getFirst()
                            )
            );
        } else if (usuario.isPersonal()) {
            validateDateInicAndEnd(dto.dataInic(), dto.dataFim());

            Page<Agendamento> agendamentosPage =
                    agendamentoRepository.findByPersonalIdOrderByDataAsc(
                            usuario.getId(),
                            dto.nome(),
                            dto.getStatusEnum(),
                            dto.getTipoAgendamentoEnum(),
                            dto.dataInic(),
                            dto.dataFim(),
                            pageable
                    );

            return agendamentosPage.map(
                    agendamento ->
                            agendamentoMapper.toResBuscarSolicitacaoPorPersonal(
                                    agendamento,
                                    agendamento.getAluno()
                                            .getTelefones()
                                            .getFirst()
                            )
            );
        }

        throw new UsuarioNaoEncontradoException();
    }

    public void validateDateInicAndEnd(LocalDateTime dateBegin, LocalDateTime dateEnd) {
        if (dateBegin != null && dateEnd == null) {
            throw new DateBeginAndEndNecessaryException("dateEnd", "dateBegin");
        } else if (dateBegin == null && dateEnd != null) {
            throw new DateBeginAndEndNecessaryException("dateBegin", "dateEnd");
        } else if (dateBegin != null && dateBegin.isAfter(dateEnd)) {
            throw new DateEndAfterBeginException("dateEnd", "dateBegin");
        }
    }

    @Transactional(readOnly = true)
    public List<AgendamentoCalendarioResponse> buscarAgendamentosParaCalendario() {
        Usuario usuario = obterUsuarioAutenticado();

        if (usuario.isAluno()) {
            List<Agendamento> agendamentos =
                    agendamentoRepository.findAgendamentoByAluno_Id(usuario.getId());

            return agendamentoMapper.resBuscarAgendamentosParaCalendarioPorAlunoList(agendamentos)
                    .stream()
                    .map(dto -> (AgendamentoCalendarioResponse) dto)
                    .toList();
        } else if (usuario.isPersonal()) {
            List<Agendamento> agendamentos =
                    agendamentoRepository.findAgendamentoByPersonal_Id(usuario.getId());

            return agendamentoMapper.resBuscarAgendamentosParaCalendarioPorPersonalList(agendamentos)
                    .stream()
                    .map(dto -> (AgendamentoCalendarioResponse) dto)
                    .toList();
        }

        throw new UsuarioNaoEncontradoException();
    }

    @Transactional(readOnly = true)
    public AgendamentoDetalheResponse buscarDadosDoAgendamentoPorId(Long agendamentoId) {
        Usuario usuario = obterUsuarioAutenticado();
        Agendamento agendamento = validarSeAgendamentoPertenceAoUsuario(agendamentoId, usuario.getEmail());

        if (usuario.isAluno()) {
            return agendamentoMapper.toResDetalhesAgendamentoAlunoDTO(agendamento);
        } else if (usuario.isPersonal()) {
            return agendamentoMapper.toResDetalhesAgendamentoPersonalDTO(agendamento);
        }

        throw new UsuarioNaoEncontradoException();
    }

    public Integer buscarContagemDeAgendamentosPorPersonalStatusData(AgendamentoStatus status, LocalDate data) {
        Usuario usuario = obterUsuarioAutenticado();
        validarSeUsuarioDoTipoPersonal(usuario);

        return agendamentoRepository.countByPersonalIdAndStatusAndOptionalData(
                usuario.getId(),
                status,
                data
        );
    }


    public List<ResListarConsultoriasRealizadasDTO> listarConsultoriasRealizadasMes(Integer quantidadeMeses) {
        Usuario usuario = obterUsuarioAutenticado();
        validarSeUsuarioDoTipoPersonal(usuario);

        return agendamentoRepository.listarConsultoriasRealizadasMes(
                        PageRequest.of(0, quantidadeMeses),
                        usuario.getId(),
                        AgendamentoStatus.CONCLUIDO
                )
                .stream()
                .map(this::converterResListarConsultoriasRealizadas)
                .toList();
    }

    public Page<ResAgendamentoByDayOfWeekDto> checkDiaSemanaAgendamentos(Pageable pageable, DiaSemana diaSemana){
        Personal personal = jpaUserDetailsService.getCurrentPersonal();

        Page<Agendamento> agendamentos = agendamentoRepository.findByPersonalIdAndDiaSemana(
                pageable,
                personal.getId(),
                diaSemana
        );

        return agendamentos.map(agendamentoMapper::toResAgendamentoByDayOfWeekDto);
    }

    public Page<ResResumoDTO> pegarAgendamentosComResumoPorAlunoId(Long alunoId, Pageable pageable){
        return resumoAgendamentoService.pegarResumoAlunoComAgendamento(alunoId, pageable);
    }

    @Transactional(readOnly = true)
    public ResMetricasTreinoAlunoDTO consultarMetricasTreinoAluno(Long alunoId, Integer dias) {
        Usuario usuarioLogado = jpaUserDetailsService.getCurrentUser();
        if (!usuarioLogado.isPersonal() && !usuarioLogado.isAdmin()) {
            throw new NaoAutorizadoException(
                    "Apenas personais e administradores podem consultar métricas de treino do aluno."
            );
        }

        int periodoDias = dias == null ? 90 : dias;
        if (periodoDias < 1 || periodoDias > 365) {
            throw new CustomApiException(
                    "O período em dias deve estar entre 1 e 365.",
                    HttpStatus.BAD_REQUEST
            );
        }

        alunoService.buscarPorId(alunoId);

        LocalDateTime agora = LocalDateTime.now();
        LocalDateTime inicio = agora.minusDays(periodoDias);
        LocalDate dataInicio = inicio.toLocalDate();
        LocalDate dataFim = agora.toLocalDate();

        long totalTreinosLong = agendamentoRepository.countByAlunoIdAndStatusAndPeriodo(
                alunoId,
                AgendamentoStatus.CONCLUIDO,
                inicio,
                agora
        );
        int totalTreinosConcluidos = (int) totalTreinosLong;
        double frequenciaSemanal = totalTreinosConcluidos == 0
                ? 0.0
                : arredondarUmaCasa(totalTreinosConcluidos / (periodoDias / 7.0));

        EnumMap<GrupoMuscular, Integer> contadores = new EnumMap<>(GrupoMuscular.class);
        for (GrupoMuscular grupo : GrupoMuscular.values()) {
            contadores.put(grupo, 0);
        }

        List<ResumoAgendamento> resumos = resumoAgendamentoRepository
                .findByAlunoIdAndAgendamentoStatusAndPeriodo(
                        alunoId,
                        AgendamentoStatus.CONCLUIDO,
                        inicio,
                        agora
                );

        int totalOcorrencias = 0;
        for (ResumoAgendamento resumo : resumos) {
            if (resumo.getGrupoMuscular() == null) {
                continue;
            }
            for (GrupoMuscular grupo : resumo.getGrupoMuscular()) {
                if (grupo == null) {
                    continue;
                }
                contadores.put(grupo, contadores.get(grupo) + 1);
                totalOcorrencias++;
            }
        }

        int maxTreinosGrupo = 0;
        List<ResDistribuicaoMuscularItemDTO> distribuicao = new ArrayList<>();
        for (GrupoMuscular grupo : GrupoMuscular.values()) {
            int quantidade = contadores.get(grupo);
            maxTreinosGrupo = Math.max(maxTreinosGrupo, quantidade);
            double percentual = totalOcorrencias == 0
                    ? 0.0
                    : arredondarUmaCasa((quantidade * 100.0) / totalOcorrencias);
            distribuicao.add(new ResDistribuicaoMuscularItemDTO(grupo, quantidade, percentual));
        }

        distribuicao.sort(
                Comparator.comparingInt(ResDistribuicaoMuscularItemDTO::quantidade).reversed()
                        .thenComparingInt(item -> item.grupoMuscular().ordinal())
        );

        return new ResMetricasTreinoAlunoDTO(
                alunoId,
                periodoDias,
                dataInicio,
                dataFim,
                totalTreinosConcluidos,
                frequenciaSemanal,
                maxTreinosGrupo,
                distribuicao
        );
    }

    private double arredondarUmaCasa(double valor) {
        return BigDecimal.valueOf(valor)
                .setScale(1, RoundingMode.HALF_UP)
                .doubleValue();
    }

    private Usuario obterUsuarioAutenticado() { return jpaUserDetailsService.getCurrentUser(); }

    public Agendamento buscarAgendamentoPorId(Long agendamentoId) {
        return agendamentoRepository.findById(agendamentoId)
                .orElseThrow(AgendamentoNaoExisteException::new);
    }

    private void validarStatusParaAprovacao(Agendamento agendamento, Usuario usuario) {
        boolean situacaoPersonalAprovando = usuario.isPersonal() &&
                agendamento.getStatus() == AgendamentoStatus.PENDENTE_PERSONAL_APROVACAO;
        boolean situacaoAlunoAprovando = usuario.isAluno() &&
                agendamento.getStatus() == AgendamentoStatus.PENDENTE_CLIENTE_APROVACAO;

        if (usuario.isAdmin() &&
                agendamento.getStatus() == AgendamentoStatus.PENDENTE_CLIENTE_APROVACAO) {
            throw new AgendamentoPersonalNaoPodeConfirmaOAgendamento();
        } else if (usuario.isAluno() &&
                agendamento.getStatus() == AgendamentoStatus.PENDENTE_PERSONAL_APROVACAO) {
            throw new AgendamentoAlunoNaoPodeConfirmaOAgendamento();
        } else if (!situacaoAlunoAprovando && !situacaoPersonalAprovando) {
            throw new AgendamentoNaoPodeSerAprovadoException();
        }
    }

    private Agendamento validarSeAgendamentoPertenceAoUsuario(Long agendamentoId, String email) {
        return agendamentoRepository.buscarPorIdEEmailDoUsuario(agendamentoId, email)
                .orElseThrow(AgendamentoNaoExisteException::new);
    }

    private void validarSeUsuarioDoTipoAluno(Usuario usuario) {
        if (usuario.isNotRole(Role.ALUNO)) {
            throw new AlunoTemAcessoApenasException();
        }
    }

    private void validarSeUsuarioDoTipoPersonal(Usuario usuario) {
        if (usuario.isNotRole(Role.PERSONAL)) {
            throw new PersonalTemAcessoApenasException();
        }
    }

    private void validarAntecedenciaDeHorarioMarcado(LocalDateTime dataHora) {
        LocalDateTime dataHoraMinima = LocalDateTime.now().plusHours(HORAS_ANTECEDENCIA_MINIMA);
        if (dataHora.isBefore(dataHoraMinima)) {
            throw new AgendamentoComAtencedenciaException();
        }
    }

    private void existeAgendamentoNesteIntervalodeDeDataEHora(
            Long alunoId,
            Long personalId,
            LocalDateTime dataInicio,
            LocalDateTime dataFim
    ) {
        boolean existeAgendamento = agendamentoRepository.existeConflito(
                alunoId,
                personalId,
                dataInicio,
                dataFim
        );
        if (existeAgendamento) {
            throw new AgendamentoExistenteNestaDataHorarioException();
        }
    }

    private void existeAgendamentoNesteIntervalodeDeDataEHoraExcluindoAgendamento(
            Long alunoId,
            Long personalId,
            LocalDateTime dataInicio,
            LocalDateTime dataFim,
            Long agendamentoId
    ) {
        boolean existeAgendamento = agendamentoRepository.existeConflitoExcluindoAgendamento(
                alunoId,
                personalId,
                dataInicio,
                dataFim,
                agendamentoId
        );
        if (existeAgendamento) {
            throw new AgendamentoExistenteNestaDataHorarioException();
        }
    }

    private LocalDateTime calcularHorarioDeAulaPorTipoAula(LocalDateTime horarioInicio, TipoAula tipoAula) {
        if (tipoAula == TipoAula.RESIDENCIAL || tipoAula == TipoAula.PRESENCIAL) {
            return horarioInicio.plusMinutes(60);
        } else if (tipoAula == TipoAula.FUNCIONAL) {
            return horarioInicio.plusMinutes(30);
        }
        throw new AgendamentoTipoDeAulaInvalido();
    }

    private ResListarConsultoriasRealizadasDTO converterResListarConsultoriasRealizadas(Object[] row) {
        return new ResListarConsultoriasRealizadasDTO(
                ((Number) row[0]).intValue(),
                ((Number) row[1]).intValue(),
                ((Number) row[2]).intValue()
        );
    }

}