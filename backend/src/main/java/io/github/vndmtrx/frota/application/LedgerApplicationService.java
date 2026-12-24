package io.github.vndmtrx.frota.application;

import io.github.vndmtrx.frota.api.dto.AbastecimentoRegistradoResponse;
import io.github.vndmtrx.frota.api.dto.ChegadaRegistradaResponse;
import io.github.vndmtrx.frota.api.dto.DomainErrorCode;
import io.github.vndmtrx.frota.api.dto.EventoLedgerResumo;
import io.github.vndmtrx.frota.api.dto.RegistrarAbastecimentoRequest;
import io.github.vndmtrx.frota.api.dto.RegistrarChegadaRequest;
import io.github.vndmtrx.frota.api.dto.RegistrarPedagioRequest;
import io.github.vndmtrx.frota.api.dto.RegistrarRetificacaoRequest;
import io.github.vndmtrx.frota.api.dto.RegistrarSaidaRequest;
import io.github.vndmtrx.frota.api.dto.SaidaRegistradaResponse;
import io.github.vndmtrx.frota.api.dto.TipoEventoDto;
import io.github.vndmtrx.frota.domain.AlertaAuditoria;
import io.github.vndmtrx.frota.domain.AlertaAuditoria.TipoAlerta;
import io.github.vndmtrx.frota.domain.CodigoErroDominio;
import io.github.vndmtrx.frota.domain.CondutorHabilitado;
import io.github.vndmtrx.frota.domain.EventoLedger;
import io.github.vndmtrx.frota.domain.EventoLedger.AbastecimentoRegistrado;
import io.github.vndmtrx.frota.domain.EventoLedger.ChegadaRegistrada;
import io.github.vndmtrx.frota.domain.EventoLedger.DivergenciaHodometroDetectada;
import io.github.vndmtrx.frota.domain.EventoLedger.EventoRetificado;
import io.github.vndmtrx.frota.domain.EventoLedger.OrigemChegada;
import io.github.vndmtrx.frota.domain.EventoLedger.PedagioRegistrado;
import io.github.vndmtrx.frota.domain.EventoLedger.SaidaRegistrada;
import io.github.vndmtrx.frota.domain.Hodometro;
import io.github.vndmtrx.frota.domain.LivroDeBordo;
import io.github.vndmtrx.frota.domain.OperacaoBloqueadaException;
import io.github.vndmtrx.frota.domain.ReferenciaReserva;
import io.github.vndmtrx.frota.domain.ResultadoRegistro;
import io.github.vndmtrx.frota.domain.ValorMonetarioAuditoria;
import io.github.vndmtrx.frota.infrastructure.idempotency.IdempotencyService;
import io.github.vndmtrx.frota.infrastructure.messaging.AlertaCriadoEvent;
import io.github.vndmtrx.frota.infrastructure.messaging.AlertaNotificacaoMessage;
import io.github.vndmtrx.frota.infrastructure.messaging.DestinatarioAlertaPort;
import io.github.vndmtrx.frota.infrastructure.persistence.AlertaAuditoriaEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.AlertaAuditoriaJpaRepository;
import io.github.vndmtrx.frota.infrastructure.persistence.CondutorEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.CondutorJpaRepository;
import io.github.vndmtrx.frota.infrastructure.persistence.LedgerEventoEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.LedgerEventoJpaRepository;
import io.github.vndmtrx.frota.infrastructure.persistence.VeiculoEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.VeiculoJpaRepository;
import io.github.vndmtrx.frota.security.AuthenticatedUser;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class LedgerApplicationService {

	private final VeiculoJpaRepository veiculoRepository;
	private final CondutorJpaRepository condutorRepository;
	private final LedgerEventoJpaRepository ledgerRepository;
	private final AlertaAuditoriaJpaRepository alertaRepository;
	private final IdempotencyService idempotencyService;
	private final CondutorDesabilitacaoService condutorDesabilitacaoService;
	private final DestinatarioAlertaPort destinatarioAlertaPort;
	private final ApplicationEventPublisher eventPublisher;
	private final LedgerMapper ledgerMapper;
	private final Clock clock;

	public LedgerApplicationService(
			VeiculoJpaRepository veiculoRepository,
			CondutorJpaRepository condutorRepository,
			LedgerEventoJpaRepository ledgerRepository,
			AlertaAuditoriaJpaRepository alertaRepository,
			IdempotencyService idempotencyService,
			CondutorDesabilitacaoService condutorDesabilitacaoService,
			DestinatarioAlertaPort destinatarioAlertaPort,
			ApplicationEventPublisher eventPublisher,
			LedgerMapper ledgerMapper,
			Clock clock
	) {
		this.veiculoRepository = veiculoRepository;
		this.condutorRepository = condutorRepository;
		this.ledgerRepository = ledgerRepository;
		this.alertaRepository = alertaRepository;
		this.idempotencyService = idempotencyService;
		this.condutorDesabilitacaoService = condutorDesabilitacaoService;
		this.destinatarioAlertaPort = destinatarioAlertaPort;
		this.eventPublisher = eventPublisher;
		this.ledgerMapper = ledgerMapper;
		this.clock = clock;
	}

	@Transactional
	public SaidaRegistradaResponse registrarSaida(
			UUID veiculoId,
			String idempotencyKey,
			RegistrarSaidaRequest request,
			AuthenticatedUser autor
	) {
		idempotencyService.validateKey(idempotencyKey);
		String signature = idempotencyService.computeSignature("SAIDA", veiculoId, autor.autorId(), request);
		Optional<IdempotencyService.IdempotencyHit> fastHit = idempotencyService.checkExisting(idempotencyKey, signature);
		if (fastHit.isPresent()) {
			return idempotencyService.deserialize(fastHit.get().responseJson(), SaidaRegistradaResponse.class);
		}

		VeiculoEntity veiculo = lockVeiculo(veiculoId);
		Optional<IdempotencyService.IdempotencyHit> lockedHit = idempotencyService.checkExisting(idempotencyKey, signature);
		if (lockedHit.isPresent()) {
			return idempotencyService.deserialize(lockedHit.get().responseJson(), SaidaRegistradaResponse.class);
		}

		CondutorEntity condutorEntity = condutorRepository.findById(request.condutorHabilitadoId())
				.orElseThrow(() -> new IllegalArgumentException(
						"Condutor informado não foi encontrado no cadastro. Procure o Setor de Gestão da Frota."
				));

		List<LedgerEventoEntity> historicoEntities = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoId);
		LivroDeBordo livro = reconstituirLivro(veiculo, historicoEntities);

		ReferenciaReserva reserva = (request.referenciaReserva() == null || request.referenciaReserva().isBlank())
				? new ReferenciaReserva.UsoSetorial(veiculo.getSetorId())
				: new ReferenciaReserva.Externa(request.referenciaReserva().trim());

		Instant agora = clock.instant();
		CondutorHabilitado condutorDomain = condutorEntity.toDomain();
		ResultadoRegistro resultado;
		try {
			resultado = livro.registrarSaida(
					idempotencyKey,
					autor.autorId(),
					condutorDomain,
					new Hodometro(request.hodometro()),
					reserva,
					request.telemetriaGps().toDomain(),
					agora
			);
		} catch (OperacaoBloqueadaException ex) {
			if (ex.getErrorCode() == CodigoErroDominio.CNH_EXPIRADA) {
				condutorDesabilitacaoService.desabilitarEmNovaTransacao(condutorEntity.getId(), agora);
				throw ex;
			}
			if (ex.getErrorCode() == CodigoErroDominio.CONDUTOR_INATIVO) {
				LocalDate hoje = agora.atZone(LivroDeBordo.FUSO_PADRAO).toLocalDate();
				if (!condutorDomain.cnhValidaEm(hoje)) {
					throw new CondutorBloqueadoApiException(
							DomainErrorCode.CNH_EXPIRADA,
							"Não foi possível liberar a saída porque o cadastro indica CNH expirada e o perfil foi desabilitado. Procure o Setor de Gestão da Frota para atualizar a habilitação."
					);
				}
				throw new CondutorBloqueadoApiException(
						DomainErrorCode.VALIDACAO_ENTRADA,
						"Não foi possível liberar a saída porque o condutor consta como desabilitado no cadastro. Procure o Setor de Gestão da Frota para regularização."
				);
			}
			throw ex;
		}

		LedgerEventoEntity ultimaSaidaAberta = encontrarUltimaSaida(historicoEntities);

		SaidaRegistrada saida = null;
		ChegadaRegistrada autoFechamento = null;
		DivergenciaHodometroDetectada divergencia = null;
		for (EventoLedger ev : resultado.eventosGerados()) {
			switch (ev) {
				case SaidaRegistrada s -> {
					saida = s;
					ledgerRepository.saveAndFlush(ledgerMapper.toEntity(
							s,
							idempotencyKey,
							request.origem().trim(),
							request.destinoPrevisto().trim(),
							null,
							null
					));
				}
				case ChegadaRegistrada c -> {
					autoFechamento = c;
					ledgerRepository.saveAndFlush(ledgerMapper.toEntity(c, null, null, null, null, null));
				}
				case DivergenciaHodometroDetectada d -> {
					divergencia = d;
					ledgerRepository.saveAndFlush(ledgerMapper.toEntity(d, null, null, null, null, null));
				}
				default -> ledgerRepository.saveAndFlush(ledgerMapper.toEntity(ev, null, null, null, null, null));
			}
		}

		for (AlertaAuditoria alerta : resultado.alertasInternosAuditoria()) {
			if (alerta.tipo() == TipoAlerta.FECHAMENTO_AUTOMATICO_VIAGEM && autoFechamento != null) {
				UUID alvoId = ultimaSaidaAberta != null ? ultimaSaidaAberta.getId() : null;
				UUID autorSaidaAnterior = ultimaSaidaAberta != null ? ultimaSaidaAberta.getAutorLancamentoId() : null;
				String email = destinatarioAlertaPort.resolverEmailPorCondutorOuAutor(autoFechamento.condutorId(), autorSaidaAnterior);
				registrarAlerta(veiculo, alerta, alvoId, email, agora);
			} else if (alerta.tipo() == TipoAlerta.DIVERGENCIA_HODOMETRO && divergencia != null) {
				String email = resolverEmailEventoAnterior(historicoEntities, divergencia.eventoAnteriorId());
				registrarAlerta(veiculo, alerta, divergencia.eventoAnteriorId(), email, agora);
			}
		}

		SaidaRegistradaResponse response = new SaidaRegistradaResponse(
				saida.id(),
				veiculoId,
				saida.registradoEmServidor(),
				autoFechamento != null && autoFechamento.origem() == OrigemChegada.AUTOMATICA_POR_NOVA_SAIDA,
				divergencia != null
		);
		idempotencyService.saveResponse(idempotencyKey, "SAIDA", veiculoId, signature, 201, response, agora);
		return response;
	}

	@Transactional
	public ChegadaRegistradaResponse registrarChegada(
			UUID veiculoId,
			String idempotencyKey,
			RegistrarChegadaRequest request,
			AuthenticatedUser autor
	) {
		idempotencyService.validateKey(idempotencyKey);
		String signature = idempotencyService.computeSignature("CHEGADA", veiculoId, autor.autorId(), request);
		Optional<IdempotencyService.IdempotencyHit> fastHit = idempotencyService.checkExisting(idempotencyKey, signature);
		if (fastHit.isPresent()) {
			return idempotencyService.deserialize(fastHit.get().responseJson(), ChegadaRegistradaResponse.class);
		}

		VeiculoEntity veiculo = lockVeiculo(veiculoId);
		Optional<IdempotencyService.IdempotencyHit> lockedHit = idempotencyService.checkExisting(idempotencyKey, signature);
		if (lockedHit.isPresent()) {
			return idempotencyService.deserialize(lockedHit.get().responseJson(), ChegadaRegistradaResponse.class);
		}

		List<LedgerEventoEntity> historicoEntities = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoId);
		LivroDeBordo livro = reconstituirLivro(veiculo, historicoEntities);

		LedgerEventoEntity ultimaSaida = encontrarUltimaSaida(historicoEntities);
		UUID condutorId = (ultimaSaida != null && ultimaSaida.getCondutorHabilitadoId() != null)
				? ultimaSaida.getCondutorHabilitadoId()
				: autor.condutorId();

		CondutorEntity condutorEntity = condutorRepository.findById(condutorId)
				.or(() -> condutorRepository.findById(autor.condutorId()))
				.orElseThrow(() -> new IllegalArgumentException(
						"Condutor da viagem não foi encontrado no cadastro. Procure o Setor de Gestão da Frota."
				));

		Instant agora = clock.instant();
		String observacao = (request.observacao() == null || request.observacao().isBlank()) ? null : request.observacao().trim();
		ResultadoRegistro resultado = livro.registrarChegada(
				idempotencyKey,
				autor.autorId(),
				condutorEntity.toDomain(),
				new Hodometro(request.hodometro()),
				request.telemetriaGps().toDomain(),
				agora
		);

		ChegadaRegistrada chegada = null;
		DivergenciaHodometroDetectada divergencia = null;
		for (EventoLedger ev : resultado.eventosGerados()) {
			switch (ev) {
				case ChegadaRegistrada c -> {
					chegada = c;
					ledgerRepository.saveAndFlush(ledgerMapper.toEntity(c, idempotencyKey, null, null, observacao, null));
				}
				case DivergenciaHodometroDetectada d -> {
					divergencia = d;
					ledgerRepository.saveAndFlush(ledgerMapper.toEntity(d, null, null, null, null, null));
				}
				default -> ledgerRepository.saveAndFlush(ledgerMapper.toEntity(ev, null, null, null, null, null));
			}
		}

		boolean cnhVencidaEmTransito = false;
		for (AlertaAuditoria alerta : resultado.alertasInternosAuditoria()) {
			if (alerta.tipo() == TipoAlerta.CNH_VENCIDA_EM_TRANSITO) {
				cnhVencidaEmTransito = true;
				condutorEntity.setHabilitado(false);
				condutorEntity.setAtualizadoEm(agora);
				condutorRepository.save(condutorEntity);
				registrarAlerta(veiculo, alerta, null, DestinatarioAlertaPort.GESTAO_FROTA_EMAIL, agora);
			} else if (alerta.tipo() == TipoAlerta.DIVERGENCIA_HODOMETRO && divergencia != null) {
				String email = resolverEmailEventoAnterior(historicoEntities, divergencia.eventoAnteriorId());
				registrarAlerta(veiculo, alerta, divergencia.eventoAnteriorId(), email, agora);
			}
		}

		ChegadaRegistradaResponse response = new ChegadaRegistradaResponse(
				chegada.id(),
				veiculoId,
				chegada.registradoEmServidor(),
				divergencia != null,
				cnhVencidaEmTransito
		);
		idempotencyService.saveResponse(idempotencyKey, "CHEGADA", veiculoId, signature, 201, response, agora);
		return response;
	}

	@Transactional
	public AbastecimentoRegistradoResponse registrarAbastecimento(
			UUID veiculoId,
			String idempotencyKey,
			RegistrarAbastecimentoRequest request,
			AuthenticatedUser autor
	) {
		idempotencyService.validateKey(idempotencyKey);
		String signature = idempotencyService.computeSignature("ABASTECIMENTO", veiculoId, autor.autorId(), request);
		Optional<IdempotencyService.IdempotencyHit> fastHit = idempotencyService.checkExisting(idempotencyKey, signature);
		if (fastHit.isPresent()) {
			return idempotencyService.deserialize(fastHit.get().responseJson(), AbastecimentoRegistradoResponse.class);
		}

		VeiculoEntity veiculo = lockVeiculo(veiculoId);
		Optional<IdempotencyService.IdempotencyHit> lockedHit = idempotencyService.checkExisting(idempotencyKey, signature);
		if (lockedHit.isPresent()) {
			return idempotencyService.deserialize(lockedHit.get().responseJson(), AbastecimentoRegistradoResponse.class);
		}

		long mililitros = toScaledLong(request.litros(), 1000, "litros");
		long precoCentavos = toScaledLong(request.precoPorLitro(), 100, "precoPorLitro");
		long valorCentavos = toScaledLong(request.valorTotal(), 100, "valorTotal");

		List<LedgerEventoEntity> historicoEntities = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoId);
		LivroDeBordo livro = reconstituirLivro(veiculo, historicoEntities);

		Instant agora = clock.instant();
		String posto = (request.posto() == null || request.posto().isBlank()) ? null : request.posto().trim();
		ResultadoRegistro resultado = livro.registrarAbastecimento(
				idempotencyKey,
				autor.autorId(),
				mililitros,
				precoCentavos,
				new ValorMonetarioAuditoria(valorCentavos),
				new Hodometro(request.hodometro()),
				request.telemetriaGps().toDomain(),
				agora
		);

		AbastecimentoRegistrado abastecimento = null;
		DivergenciaHodometroDetectada divergenciaHodometro = null;
		for (EventoLedger ev : resultado.eventosGerados()) {
			switch (ev) {
				case AbastecimentoRegistrado a -> {
					abastecimento = a;
					ledgerRepository.saveAndFlush(ledgerMapper.toEntity(a, idempotencyKey, null, null, null, posto));
				}
				case DivergenciaHodometroDetectada d -> {
					divergenciaHodometro = d;
					ledgerRepository.saveAndFlush(ledgerMapper.toEntity(d, null, null, null, null, null));
				}
				default -> ledgerRepository.saveAndFlush(ledgerMapper.toEntity(ev, null, null, null, null, null));
			}
		}

		boolean divergenciaAritmetica = false;
		for (AlertaAuditoria alerta : resultado.alertasInternosAuditoria()) {
			if (alerta.tipo() == TipoAlerta.DISCREPANCIA_ARITMETICA_ABASTECIMENTO) {
				divergenciaAritmetica = true;
				registrarAlerta(veiculo, alerta, null, DestinatarioAlertaPort.GESTAO_FROTA_EMAIL, agora);
			} else if (alerta.tipo() == TipoAlerta.DIVERGENCIA_HODOMETRO && divergenciaHodometro != null) {
				String email = resolverEmailEventoAnterior(historicoEntities, divergenciaHodometro.eventoAnteriorId());
				registrarAlerta(veiculo, alerta, divergenciaHodometro.eventoAnteriorId(), email, agora);
			}
		}

		AbastecimentoRegistradoResponse response = new AbastecimentoRegistradoResponse(
				abastecimento.id(),
				veiculoId,
				abastecimento.registradoEmServidor(),
				divergenciaAritmetica
		);
		idempotencyService.saveResponse(idempotencyKey, "ABASTECIMENTO", veiculoId, signature, 201, response, agora);
		return response;
	}

	@Transactional
	public EventoLedgerResumo registrarPedagio(
			UUID veiculoId,
			String idempotencyKey,
			RegistrarPedagioRequest request,
			AuthenticatedUser autor
	) {
		idempotencyService.validateKey(idempotencyKey);
		String signature = idempotencyService.computeSignature("PEDAGIO", veiculoId, autor.autorId(), request);
		Optional<IdempotencyService.IdempotencyHit> fastHit = idempotencyService.checkExisting(idempotencyKey, signature);
		if (fastHit.isPresent()) {
			return idempotencyService.deserialize(fastHit.get().responseJson(), EventoLedgerResumo.class);
		}

		VeiculoEntity veiculo = lockVeiculo(veiculoId);
		Optional<IdempotencyService.IdempotencyHit> lockedHit = idempotencyService.checkExisting(idempotencyKey, signature);
		if (lockedHit.isPresent()) {
			return idempotencyService.deserialize(lockedHit.get().responseJson(), EventoLedgerResumo.class);
		}

		long valorCentavos = toScaledLong(request.valorPago(), 100, "valorPago");

		List<LedgerEventoEntity> historicoEntities = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoId);
		LivroDeBordo livro = reconstituirLivro(veiculo, historicoEntities);

		Instant agora = clock.instant();
		ResultadoRegistro resultado = livro.registrarPedagio(
				idempotencyKey,
				autor.autorId(),
				new ValorMonetarioAuditoria(valorCentavos),
				request.telemetriaGps().toDomain(),
				agora
		);

		PedagioRegistrado pedagio = (PedagioRegistrado) resultado.eventosGerados().getFirst();
		ledgerRepository.saveAndFlush(ledgerMapper.toEntity(pedagio, idempotencyKey, null, null, null, request.praca().trim()));

		EventoLedgerResumo response = EventoLedgerResumo.simples(
				pedagio.id(),
				veiculoId,
				TipoEventoDto.PEDAGIO,
				pedagio.registradoEmServidor(),
				null,
				false
		);
		idempotencyService.saveResponse(idempotencyKey, "PEDAGIO", veiculoId, signature, 201, response, agora);
		return response;
	}

	@Transactional
	public EventoLedgerResumo registrarRetificacao(
			UUID eventoId,
			String idempotencyKey,
			RegistrarRetificacaoRequest request,
			AuthenticatedUser autor
	) {
		idempotencyService.validateKey(idempotencyKey);
		if (!autor.hasRole(LivroDeBordo.PAPEL_GESTAO_FROTA)) {
			throw new OperacaoBloqueadaException(
					CodigoErroDominio.RETIFICACAO_NAO_AUTORIZADA,
					"Apenas o Setor de Gestão da Frota pode emitir retificações."
			);
		}

		LedgerEventoEntity eventoAlvo = ledgerRepository.findById(eventoId)
				.orElseThrow(() -> new ResourceNotFoundException(
						DomainErrorCode.VALIDACAO_ENTRADA,
						"Evento referenciado não encontrado no livro de bordo: " + eventoId
				));
		UUID veiculoId = eventoAlvo.getVeiculoId();

		String signature = idempotencyService.computeSignature("RETIFICACAO", veiculoId, autor.autorId(), new RetificacaoSigPayload(eventoId, request));
		Optional<IdempotencyService.IdempotencyHit> fastHit = idempotencyService.checkExisting(idempotencyKey, signature);
		if (fastHit.isPresent()) {
			return idempotencyService.deserialize(fastHit.get().responseJson(), EventoLedgerResumo.class);
		}

		VeiculoEntity veiculo = lockVeiculo(veiculoId);
		Optional<IdempotencyService.IdempotencyHit> lockedHit = idempotencyService.checkExisting(idempotencyKey, signature);
		if (lockedHit.isPresent()) {
			return idempotencyService.deserialize(lockedHit.get().responseJson(), EventoLedgerResumo.class);
		}

		List<LedgerEventoEntity> historicoEntities = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoId);
		LivroDeBordo livro = reconstituirLivro(veiculo, historicoEntities);

		Instant agora = clock.instant();
		ResultadoRegistro resultado = livro.registrarRetificacao(
				idempotencyKey,
				autor.autorId(),
				autor.primaryRole(),
				eventoId,
				new Hodometro(request.novoHodometro()),
				request.motivo().trim(),
				agora
		);

		EventoRetificado retificacao = (EventoRetificado) resultado.eventosGerados().getFirst();
		ledgerRepository.saveAndFlush(ledgerMapper.toEntity(retificacao, idempotencyKey, null, null, null, null));

		List<AlertaAuditoriaEntity> pendentes = alertaRepository.findNaoResolvidosPorEvento(eventoId);
		for (AlertaAuditoriaEntity alerta : pendentes) {
			alerta.marcarResolvido(retificacao.id(), agora);
		}
		alertaRepository.saveAll(pendentes);

		EventoLedgerResumo response = EventoLedgerResumo.simples(
				retificacao.id(),
				veiculoId,
				TipoEventoDto.RETIFICACAO,
				retificacao.registradoEmServidor(),
				retificacao.novoHodometroEfetivo().km(),
				false
		);
		idempotencyService.saveResponse(idempotencyKey, "RETIFICACAO", veiculoId, signature, 201, response, agora);
		return response;
	}

	private record RetificacaoSigPayload(UUID eventoId, RegistrarRetificacaoRequest request) {
	}

	private VeiculoEntity lockVeiculo(UUID veiculoId) {
		return veiculoRepository.findByIdForUpdate(veiculoId)
				.orElseThrow(() -> new ResourceNotFoundException(
						DomainErrorCode.VEICULO_NAO_ENCONTRADO,
						"Veículo não encontrado para o identificador informado."
				));
	}

	private LivroDeBordo reconstituirLivro(VeiculoEntity veiculo, List<LedgerEventoEntity> historicoEntities) {
		List<EventoLedger> historico = historicoEntities.stream()
				.map(e -> ledgerMapper.toDomain(e, veiculo.getSetorId()))
				.toList();
		return LivroDeBordo.reconstituir(
				veiculo.getId(),
				veiculo.isAtivo(),
				new Hodometro(veiculo.getHodometroInicial()),
				historico
		);
	}

	private LedgerEventoEntity encontrarUltimaSaida(List<LedgerEventoEntity> historicoEntities) {
		for (int i = historicoEntities.size() - 1; i >= 0; i--) {
			LedgerEventoEntity e = historicoEntities.get(i);
			if ("SAIDA".equals(e.getTipoEvento())) {
				return e;
			}
		}
		return null;
	}

	private String resolverEmailEventoAnterior(List<LedgerEventoEntity> historicoEntities, UUID eventoAnteriorId) {
		if (eventoAnteriorId == null) {
			return DestinatarioAlertaPort.GESTAO_FROTA_EMAIL;
		}
		return historicoEntities.stream()
				.filter(e -> eventoAnteriorId.equals(e.getId()))
				.findFirst()
				.map(e -> destinatarioAlertaPort.resolverEmailPorCondutorOuAutor(
						e.getCondutorHabilitadoId(),
						e.getAutorLancamentoId()
				))
				.orElse(DestinatarioAlertaPort.GESTAO_FROTA_EMAIL);
	}

	private void registrarAlerta(
			VeiculoEntity veiculo,
			AlertaAuditoria alerta,
			UUID eventoAlvoId,
			String destinatarioEmail,
			Instant agora
	) {
		UUID alertaId = UUID.randomUUID();
		AlertaAuditoriaEntity entity = new AlertaAuditoriaEntity(
				alertaId,
				veiculo.getId(),
				alerta.eventoOrigemId(),
				eventoAlvoId,
				destinatarioEmail,
				alerta.tipo().name(),
				alerta.detalhe(),
				agora
		);
		alertaRepository.save(entity);
		eventPublisher.publishEvent(new AlertaCriadoEvent(new AlertaNotificacaoMessage(
				alertaId,
				veiculo.getId(),
				veiculo.getPlaca(),
				alerta.tipo().name(),
				destinatarioEmail,
				alerta.detalhe(),
				agora
		)));
	}

	private long toScaledLong(BigDecimal value, long multiplier, String fieldName) {
		try {
			return value.multiply(BigDecimal.valueOf(multiplier))
					.setScale(0, RoundingMode.HALF_UP)
					.longValueExact();
		} catch (ArithmeticException ex) {
			throw new IllegalArgumentException("Valor inválido para " + fieldName + ": " + value);
		}
	}
}
