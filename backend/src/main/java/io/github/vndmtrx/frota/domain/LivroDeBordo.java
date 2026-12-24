package io.github.vndmtrx.frota.domain;

import io.github.vndmtrx.frota.domain.AlertaAuditoria.TipoAlerta;
import io.github.vndmtrx.frota.domain.EventoLedger.AbastecimentoRegistrado;
import io.github.vndmtrx.frota.domain.EventoLedger.ChegadaRegistrada;
import io.github.vndmtrx.frota.domain.EventoLedger.DivergenciaHodometroDetectada;
import io.github.vndmtrx.frota.domain.EventoLedger.EventoRetificado;
import io.github.vndmtrx.frota.domain.EventoLedger.OrigemChegada;
import io.github.vndmtrx.frota.domain.EventoLedger.PedagioRegistrado;
import io.github.vndmtrx.frota.domain.EventoLedger.SaidaRegistrada;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

public class LivroDeBordo {

	public static final ZoneId FUSO_PADRAO = ZoneId.of("America/Sao_Paulo");
	public static final String PAPEL_GESTAO_FROTA = "ROLE_GESTAO_FROTA";

	private final UUID veiculoId;
	private final boolean veiculoAtivo;
	private final ZoneId fusoOperacional;
	private boolean viagemEmAndamento;
	private UUID condutorViagemAtualId;
	private Hodometro ultimoHodometroEfetivo;
	private UUID ultimoEventoHodometroId;
	private final List<EventoLedger> eventos = new ArrayList<>();
	private final Map<String, RegistroIdempotencia> chavesIdempotencia = new HashMap<>();

	private record RegistroIdempotencia(String assinaturaPayload, ResultadoRegistro resultado) {
	}

	public LivroDeBordo(UUID veiculoId, boolean veiculoAtivo, Hodometro hodometroInicial) {
		this(veiculoId, veiculoAtivo, hodometroInicial, FUSO_PADRAO);
	}

	public LivroDeBordo(UUID veiculoId, boolean veiculoAtivo, Hodometro hodometroInicial, ZoneId fusoOperacional) {
		this.veiculoId = Objects.requireNonNull(veiculoId, "veiculoId é obrigatório");
		this.veiculoAtivo = veiculoAtivo;
		this.ultimoHodometroEfetivo = Objects.requireNonNull(hodometroInicial, "hodometroInicial é obrigatório");
		this.fusoOperacional = Objects.requireNonNull(fusoOperacional, "fusoOperacional é obrigatório");
	}

	public static LivroDeBordo reconstituir(
			UUID veiculoId,
			boolean veiculoAtivo,
			Hodometro hodometroInicial,
			List<EventoLedger> historicoOrdenado
	) {
		return reconstituir(veiculoId, veiculoAtivo, hodometroInicial, FUSO_PADRAO, historicoOrdenado);
	}

	public static LivroDeBordo reconstituir(
			UUID veiculoId,
			boolean veiculoAtivo,
			Hodometro hodometroInicial,
			ZoneId fusoOperacional,
			List<EventoLedger> historicoOrdenado
	) {
		Objects.requireNonNull(historicoOrdenado, "historicoOrdenado é obrigatório");
		LivroDeBordo livro = new LivroDeBordo(veiculoId, veiculoAtivo, hodometroInicial, fusoOperacional);
		for (EventoLedger evento : historicoOrdenado) {
			Objects.requireNonNull(evento, "evento do histórico não pode ser nulo");
			if (!veiculoId.equals(evento.veiculoId())) {
				throw new IllegalArgumentException("Evento pertence a outro veículo: " + evento.veiculoId());
			}
			livro.eventos.add(evento);
			switch (evento) {
				case SaidaRegistrada s -> {
					livro.viagemEmAndamento = true;
					livro.condutorViagemAtualId = s.condutorId();
					livro.atualizarHodometroNaReconstituicao(s.id(), s.hodometro());
				}
				case ChegadaRegistrada c -> {
					livro.viagemEmAndamento = false;
					livro.condutorViagemAtualId = null;
					livro.atualizarHodometroNaReconstituicao(c.id(), c.hodometro());
				}
				case AbastecimentoRegistrado a -> livro.atualizarHodometroNaReconstituicao(a.id(), a.hodometro());
				case PedagioRegistrado _, DivergenciaHodometroDetectada _ -> {
					// Eventos sem impacto no estado de viagem ou no último hodômetro efetivo.
				}
				case EventoRetificado r -> {
					livro.ultimoHodometroEfetivo = r.novoHodometroEfetivo();
					livro.ultimoEventoHodometroId = r.id();
				}
			}
		}
		return livro;
	}

	private void atualizarHodometroNaReconstituicao(UUID eventoId, Hodometro hodometroEvento) {
		if (!hodometroEvento.ehMenorQue(ultimoHodometroEfetivo)) {
			ultimoHodometroEfetivo = hodometroEvento;
			ultimoEventoHodometroId = eventoId;
		}
	}

	public ResultadoRegistro registrarSaida(
			String idempotencyKey,
			UUID autorLancamentoId,
			CondutorHabilitado condutor,
			Hodometro hodometro,
			ReferenciaReserva referenciaReserva,
			LeituraGps leituraGps,
			Instant agora
	) {
		exigirVeiculoAtivo();
		Objects.requireNonNull(autorLancamentoId, "autorLancamentoId é obrigatório");
		Objects.requireNonNull(condutor, "condutor é obrigatório");
		Objects.requireNonNull(hodometro, "hodometro é obrigatório");
		Objects.requireNonNull(referenciaReserva, "referenciaReserva é obrigatória");
		Objects.requireNonNull(leituraGps, "leituraGps é obrigatória");
		Objects.requireNonNull(agora, "agora é obrigatório");

		String assinatura = "SAIDA:" + autorLancamentoId + ":" + condutor.id() + ":" + hodometro.km() + ":" + referenciaReserva;
		Optional<ResultadoRegistro> anterior = verificarIdempotencia(idempotencyKey, assinatura);
		if (anterior.isPresent()) {
			return anterior.get();
		}

		if (!condutor.ativo()) {
			throw new OperacaoBloqueadaException(
					CodigoErroDominio.CONDUTOR_INATIVO,
					"Saída bloqueada: condutor desabilitado até regularização cadastral."
			);
		}
		LocalDate hoje = agora.atZone(fusoOperacional).toLocalDate();
		if (!condutor.cnhValidaEm(hoje)) {
			throw new OperacaoBloqueadaException(
					CodigoErroDominio.CNH_EXPIRADA,
					"Saída bloqueada: CNH expirada até regularização."
			);
		}

		List<EventoLedger> gerados = new ArrayList<>();
		List<AlertaAuditoria> alertas = new ArrayList<>();

		if (viagemEmAndamento) {
			ChegadaRegistrada fechamentoAuto = new ChegadaRegistrada(
					UUID.randomUUID(),
					veiculoId,
					autorLancamentoId,
					condutorViagemAtualId,
					hodometro,
					OrigemChegada.AUTOMATICA_POR_NOVA_SAIDA,
					leituraGps,
					agora
			);
			gerados.add(fechamentoAuto);
			alertas.add(new AlertaAuditoria(
					TipoAlerta.FECHAMENTO_AUTOMATICO_VIAGEM,
					fechamentoAuto.id(),
					"Viagem anterior fechada automaticamente por nova saída."
			));
		}

		SaidaRegistrada saida = new SaidaRegistrada(
				UUID.randomUUID(),
				veiculoId,
				autorLancamentoId,
				condutor.id(),
				hodometro,
				referenciaReserva,
				leituraGps,
				agora
		);
		gerados.add(saida);
		avaliarHodometro(saida.id(), autorLancamentoId, hodometro, agora, gerados, alertas);

		eventos.addAll(gerados);
		viagemEmAndamento = true;
		condutorViagemAtualId = condutor.id();

		return registrarResultado(idempotencyKey, assinatura, gerados, alertas);
	}

	public ResultadoRegistro registrarChegada(
			String idempotencyKey,
			UUID autorLancamentoId,
			CondutorHabilitado condutor,
			Hodometro hodometro,
			LeituraGps leituraGps,
			Instant agora
	) {
		exigirVeiculoAtivo();
		Objects.requireNonNull(autorLancamentoId, "autorLancamentoId é obrigatório");
		Objects.requireNonNull(condutor, "condutor é obrigatório");
		Objects.requireNonNull(hodometro, "hodometro é obrigatório");
		Objects.requireNonNull(leituraGps, "leituraGps é obrigatória");
		Objects.requireNonNull(agora, "agora é obrigatório");

		String assinatura = "CHEGADA:" + autorLancamentoId + ":" + condutor.id() + ":" + hodometro.km();
		Optional<ResultadoRegistro> anterior = verificarIdempotencia(idempotencyKey, assinatura);
		if (anterior.isPresent()) {
			return anterior.get();
		}

		if (!viagemEmAndamento) {
			throw new OperacaoBloqueadaException(
					CodigoErroDominio.CHEGADA_SEM_VIAGEM_ABERTA,
					"Não há viagem em andamento para este veículo. Acione o Setor de Gestão da Frota."
			);
		}

		List<EventoLedger> gerados = new ArrayList<>();
		List<AlertaAuditoria> alertas = new ArrayList<>();

		ChegadaRegistrada chegada = new ChegadaRegistrada(
				UUID.randomUUID(),
				veiculoId,
				autorLancamentoId,
				condutor.id(),
				hodometro,
				OrigemChegada.MANUAL,
				leituraGps,
				agora
		);
		gerados.add(chegada);

		LocalDate hoje = agora.atZone(fusoOperacional).toLocalDate();
		if (!condutor.cnhValidaEm(hoje)) {
			alertas.add(new AlertaAuditoria(
					TipoAlerta.CNH_VENCIDA_EM_TRANSITO,
					chegada.id(),
					"CNH venceu durante a viagem; chegada registrada e condutor deve ser desabilitado."
			));
		}

		avaliarHodometro(chegada.id(), autorLancamentoId, hodometro, agora, gerados, alertas);

		eventos.addAll(gerados);
		viagemEmAndamento = false;
		condutorViagemAtualId = null;

		return registrarResultado(idempotencyKey, assinatura, gerados, alertas);
	}

	public ResultadoRegistro registrarAbastecimento(
			String idempotencyKey,
			UUID autorLancamentoId,
			long mililitros,
			long precoPorLitroCentavos,
			ValorMonetarioAuditoria valorTotalInformado,
			Hodometro hodometro,
			LeituraGps leituraGps,
			Instant agora
	) {
		exigirVeiculoAtivo();
		Objects.requireNonNull(autorLancamentoId, "autorLancamentoId é obrigatório");
		Objects.requireNonNull(valorTotalInformado, "valorTotalInformado é obrigatório");
		Objects.requireNonNull(hodometro, "hodometro é obrigatório");
		Objects.requireNonNull(leituraGps, "leituraGps é obrigatória");
		Objects.requireNonNull(agora, "agora é obrigatório");
		if (mililitros <= 0 || precoPorLitroCentavos <= 0) {
			throw new IllegalArgumentException("Volume e preço por litro devem ser maiores que zero.");
		}

		String assinatura = "ABASTECIMENTO:" + autorLancamentoId + ":" + mililitros + ":" + precoPorLitroCentavos
				+ ":" + valorTotalInformado.centavos() + ":" + hodometro.km();
		Optional<ResultadoRegistro> anterior = verificarIdempotencia(idempotencyKey, assinatura);
		if (anterior.isPresent()) {
			return anterior.get();
		}

		long produto = Math.multiplyExact(mililitros, precoPorLitroCentavos);
		long esperadoCentavos = (produto + 500L) / 1000L;
		ValorMonetarioAuditoria valorEsperado = new ValorMonetarioAuditoria(esperadoCentavos);

		List<EventoLedger> gerados = new ArrayList<>();
		List<AlertaAuditoria> alertas = new ArrayList<>();

		AbastecimentoRegistrado abastecimento = new AbastecimentoRegistrado(
				UUID.randomUUID(),
				veiculoId,
				autorLancamentoId,
				hodometro,
				mililitros,
				precoPorLitroCentavos,
				valorTotalInformado,
				leituraGps,
				agora
		);
		gerados.add(abastecimento);

		if (valorTotalInformado.excedeTolerancia(valorEsperado)) {
			alertas.add(new AlertaAuditoria(
					TipoAlerta.DISCREPANCIA_ARITMETICA_ABASTECIMENTO,
					abastecimento.id(),
					"Diferença de " + valorTotalInformado.diferencaAbsolutaCentavos(valorEsperado)
							+ " centavos entre o valor informado e o calculado."
			));
		}

		avaliarHodometro(abastecimento.id(), autorLancamentoId, hodometro, agora, gerados, alertas);
		eventos.addAll(gerados);

		return registrarResultado(idempotencyKey, assinatura, gerados, alertas);
	}

	public ResultadoRegistro registrarPedagio(
			String idempotencyKey,
			UUID autorLancamentoId,
			ValorMonetarioAuditoria valorPago,
			LeituraGps leituraGps,
			Instant agora
	) {
		exigirVeiculoAtivo();
		Objects.requireNonNull(autorLancamentoId, "autorLancamentoId é obrigatório");
		Objects.requireNonNull(valorPago, "valorPago é obrigatório");
		Objects.requireNonNull(leituraGps, "leituraGps é obrigatória");
		Objects.requireNonNull(agora, "agora é obrigatório");

		String assinatura = "PEDAGIO:" + autorLancamentoId + ":" + valorPago.centavos();
		Optional<ResultadoRegistro> anterior = verificarIdempotencia(idempotencyKey, assinatura);
		if (anterior.isPresent()) {
			return anterior.get();
		}

		PedagioRegistrado pedagio = new PedagioRegistrado(
				UUID.randomUUID(),
				veiculoId,
				autorLancamentoId,
				valorPago,
				leituraGps,
				agora
		);
		eventos.add(pedagio);

		return registrarResultado(idempotencyKey, assinatura, List.of(pedagio), List.of());
	}

	public ResultadoRegistro registrarRetificacao(
			String idempotencyKey,
			UUID autorGestaoId,
			String papelAutor,
			UUID eventoReferenciadoId,
			Hodometro novoHodometroEfetivo,
			String motivo,
			Instant agora
	) {
		Objects.requireNonNull(autorGestaoId, "autorGestaoId é obrigatório");
		Objects.requireNonNull(eventoReferenciadoId, "eventoReferenciadoId é obrigatório");
		Objects.requireNonNull(novoHodometroEfetivo, "novoHodometroEfetivo é obrigatório");
		Objects.requireNonNull(agora, "agora é obrigatório");

		if (!PAPEL_GESTAO_FROTA.equals(papelAutor)) {
			throw new OperacaoBloqueadaException(
					CodigoErroDominio.RETIFICACAO_NAO_AUTORIZADA,
					"Apenas o Setor de Gestão da Frota pode emitir retificações."
			);
		}

		String assinatura = "RETIFICACAO:" + autorGestaoId + ":" + eventoReferenciadoId
				+ ":" + novoHodometroEfetivo.km() + ":" + motivo;
		Optional<ResultadoRegistro> anterior = verificarIdempotencia(idempotencyKey, assinatura);
		if (anterior.isPresent()) {
			return anterior.get();
		}

		boolean eventoExiste = eventos.stream().anyMatch(e -> e.id().equals(eventoReferenciadoId));
		if (!eventoExiste) {
			throw new OperacaoBloqueadaException(
					CodigoErroDominio.EVENTO_REFERENCIADO_INEXISTENTE,
					"Evento referenciado não encontrado no livro de bordo: " + eventoReferenciadoId
			);
		}

		EventoRetificado retificacao = new EventoRetificado(
				UUID.randomUUID(),
				veiculoId,
				autorGestaoId,
				eventoReferenciadoId,
				novoHodometroEfetivo,
				motivo,
				agora
		);
		eventos.add(retificacao);
		ultimoHodometroEfetivo = novoHodometroEfetivo;
		ultimoEventoHodometroId = retificacao.id();

		return registrarResultado(idempotencyKey, assinatura, List.of(retificacao), List.of());
	}

	private void avaliarHodometro(
			UUID eventoNovoId,
			UUID autorLancamentoId,
			Hodometro hodometroInformado,
			Instant agora,
			List<EventoLedger> gerados,
			List<AlertaAuditoria> alertas
	) {
		if (hodometroInformado.ehMenorQue(ultimoHodometroEfetivo)) {
			DivergenciaHodometroDetectada divergencia = new DivergenciaHodometroDetectada(
					UUID.randomUUID(),
					veiculoId,
					autorLancamentoId,
					ultimoEventoHodometroId,
					eventoNovoId,
					ultimoHodometroEfetivo,
					hodometroInformado,
					agora
			);
			gerados.add(divergencia);
			alertas.add(new AlertaAuditoria(
					TipoAlerta.DIVERGENCIA_HODOMETRO,
					eventoNovoId,
					"Hodômetro informado (" + hodometroInformado.km() + ") menor que o efetivo (" + ultimoHodometroEfetivo.km() + ")."
			));
		} else {
			ultimoHodometroEfetivo = hodometroInformado;
			ultimoEventoHodometroId = eventoNovoId;
		}
	}

	private ResultadoRegistro registrarResultado(
			String idempotencyKey,
			String assinatura,
			List<EventoLedger> gerados,
			List<AlertaAuditoria> alertas
	) {
		ResultadoRegistro resultado = new ResultadoRegistro(
				List.copyOf(gerados),
				List.copyOf(alertas),
				false
		);
		chavesIdempotencia.put(idempotencyKey, new RegistroIdempotencia(assinatura, resultado));
		return resultado;
	}

	private void exigirVeiculoAtivo() {
		if (!veiculoAtivo) {
			throw new OperacaoBloqueadaException(
					CodigoErroDominio.VEICULO_INATIVO,
					"Veículo inativo não aceita novos lançamentos."
			);
		}
	}

	private Optional<ResultadoRegistro> verificarIdempotencia(String idempotencyKey, String assinaturaPayload) {
		if (idempotencyKey == null || idempotencyKey.isBlank()) {
			throw new IllegalArgumentException("idempotencyKey é obrigatória e não pode ser vazia.");
		}
		return Optional.ofNullable(chavesIdempotencia.get(idempotencyKey))
				.map(existente -> {
					if (!existente.assinaturaPayload().equals(assinaturaPayload)) {
						throw new OperacaoBloqueadaException(
								CodigoErroDominio.IDEMPOTENCY_CONFLICT,
								"Mesma Idempotency-Key reutilizada com payload diferente."
						);
					}
					return new ResultadoRegistro(
							existente.resultado().eventosGerados(),
							existente.resultado().alertasInternosAuditoria(),
							true
					);
				});
	}

	public List<EventoLedger> getEventos() {
		return Collections.unmodifiableList(eventos);
	}

	public boolean isViagemEmAndamento() {
		return viagemEmAndamento;
	}

	public Hodometro getUltimoHodometroEfetivo() {
		return ultimoHodometroEfetivo;
	}
}
