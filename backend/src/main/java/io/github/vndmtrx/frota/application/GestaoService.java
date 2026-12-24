package io.github.vndmtrx.frota.application;

import io.github.vndmtrx.frota.api.dto.AtualizarCondutorRequest;
import io.github.vndmtrx.frota.api.dto.AtualizarVeiculoRequest;
import io.github.vndmtrx.frota.api.dto.AuditoriaEventoPage;
import io.github.vndmtrx.frota.api.dto.CondutorPage;
import io.github.vndmtrx.frota.api.dto.CondutorPublicoResponse;
import io.github.vndmtrx.frota.api.dto.CondutorResponse;
import io.github.vndmtrx.frota.api.dto.CriarCondutorRequest;
import io.github.vndmtrx.frota.api.dto.CriarVeiculoRequest;
import io.github.vndmtrx.frota.api.dto.DomainErrorCode;
import io.github.vndmtrx.frota.api.dto.EventoLedgerResumo;
import io.github.vndmtrx.frota.api.dto.PageMeta;
import io.github.vndmtrx.frota.api.dto.TipoEventoDto;
import io.github.vndmtrx.frota.api.dto.VeiculoGestaoPage;
import io.github.vndmtrx.frota.api.dto.VeiculoGestaoResponse;
import io.github.vndmtrx.frota.infrastructure.persistence.AlertaAuditoriaEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.AlertaAuditoriaJpaRepository;
import io.github.vndmtrx.frota.infrastructure.persistence.CondutorEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.CondutorJpaRepository;
import io.github.vndmtrx.frota.infrastructure.persistence.LedgerEventoEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.LedgerEventoJpaRepository;
import io.github.vndmtrx.frota.infrastructure.persistence.VeiculoEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.VeiculoJpaRepository;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class GestaoService {

	private static final Set<String> SORT_FIELDS_VEICULO = Set.of("placa", "modelo", "setor", "status", "criadoEm", "atualizadoEm");
	private static final Set<String> SORT_FIELDS_AUDITORIA = Set.of("registradoEm", "seq", "tipoEvento", "hodometro");

	private final VeiculoJpaRepository veiculoRepository;
	private final CondutorJpaRepository condutorRepository;
	private final LedgerEventoJpaRepository ledgerRepository;
	private final AlertaAuditoriaJpaRepository alertaRepository;
	private final Clock clock;

	public GestaoService(
			VeiculoJpaRepository veiculoRepository,
			CondutorJpaRepository condutorRepository,
			LedgerEventoJpaRepository ledgerRepository,
			AlertaAuditoriaJpaRepository alertaRepository,
			Clock clock
	) {
		this.veiculoRepository = veiculoRepository;
		this.condutorRepository = condutorRepository;
		this.ledgerRepository = ledgerRepository;
		this.alertaRepository = alertaRepository;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<CondutorPublicoResponse> listarCondutoresPublicos() {
		return condutorRepository.findByHabilitadoTrueOrderByNomeAsc().stream()
				.map(c -> new CondutorPublicoResponse(
						c.getId(),
						c.getNome(),
						c.getMatriculaCorporativa(),
						c.isHabilitado()
				))
				.toList();
	}

	@Transactional(readOnly = true)
	public VeiculoGestaoPage listarVeiculos(int page, int size, String sortParam) {
		Pageable pageable = PageRequest.of(
				Math.max(page, 0),
				Math.clamp(size, 1, 100),
				parseSort(sortParam, SORT_FIELDS_VEICULO, "placa", Sort.Direction.ASC)
		);
		Page<VeiculoEntity> result = veiculoRepository.findAll(pageable);
		List<VeiculoGestaoResponse> content = result.getContent().stream()
				.map(this::toVeiculoResponse)
				.toList();
		return new VeiculoGestaoPage(
				content,
				new PageMeta(result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages())
		);
	}

	@Transactional
	public VeiculoGestaoResponse cadastrarVeiculo(CriarVeiculoRequest request) {
		Instant agora = clock.instant();
		String setorLimpo = request.setor().trim();
		UUID setorId = deriveSetorId(setorLimpo);
		VeiculoEntity entity = new VeiculoEntity(
				UUID.randomUUID(),
				request.placa().trim().toUpperCase(Locale.ROOT),
				request.modelo().trim(),
				setorLimpo,
				setorId,
				"ATIVO",
				0,
				agora
		);
		veiculoRepository.saveAndFlush(entity);
		return toVeiculoResponse(entity);
	}

	@Transactional
	public VeiculoGestaoResponse atualizarVeiculo(UUID veiculoId, AtualizarVeiculoRequest request) {
		VeiculoEntity entity = veiculoRepository.findById(veiculoId)
				.orElseThrow(() -> new ResourceNotFoundException(
						DomainErrorCode.VEICULO_NAO_ENCONTRADO,
						"Veículo não encontrado para o identificador informado."
				));
		if (request.placa() != null && !request.placa().isBlank()) {
			entity.setPlaca(request.placa().trim().toUpperCase(Locale.ROOT));
		}
		if (request.setor() != null && !request.setor().isBlank()) {
			String setorLimpo = request.setor().trim();
			entity.setSetor(setorLimpo);
			entity.setSetorId(deriveSetorId(setorLimpo));
		}
		if (request.status() != null && !request.status().isBlank()) {
			entity.setStatus(request.status().trim().toUpperCase(Locale.ROOT));
		}
		entity.setAtualizadoEm(clock.instant());
		veiculoRepository.saveAndFlush(entity);
		return toVeiculoResponse(entity);
	}

	@Transactional(readOnly = true)
	public CondutorPage listarCondutores(int page, int size) {
		Pageable pageable = PageRequest.of(
				Math.max(page, 0),
				Math.clamp(size, 1, 100),
				Sort.by(Sort.Direction.ASC, "nome")
		);
		Page<CondutorEntity> result = condutorRepository.findAll(pageable);
		List<CondutorResponse> content = result.getContent().stream()
				.map(this::toCondutorResponse)
				.toList();
		return new CondutorPage(
				content,
				new PageMeta(result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages())
		);
	}

	@Transactional
	public CondutorResponse cadastrarCondutor(CriarCondutorRequest request) {
		Instant agora = clock.instant();
		String matricula = request.matriculaCorporativa().trim();
		String email = matricula.toLowerCase(Locale.ROOT) + "@frota.local";
		CondutorEntity entity = new CondutorEntity(
				UUID.randomUUID(),
				request.nome().trim(),
				matricula,
				email,
				request.validadeCnh(),
				true,
				agora
		);
		condutorRepository.saveAndFlush(entity);
		return toCondutorResponse(entity);
	}

	@Transactional
	public CondutorResponse atualizarCondutor(UUID condutorId, AtualizarCondutorRequest request) {
		CondutorEntity entity = condutorRepository.findById(condutorId)
				.orElseThrow(() -> new ResourceNotFoundException(
						DomainErrorCode.VALIDACAO_ENTRADA,
						"Condutor não encontrado para o identificador informado."
				));
		if (request.validadeCnh() != null) {
			entity.setValidadeCnh(request.validadeCnh());
		}
		if (request.habilitado() != null) {
			entity.setHabilitado(request.habilitado());
		}
		entity.setAtualizadoEm(clock.instant());
		condutorRepository.saveAndFlush(entity);
		return toCondutorResponse(entity);
	}

	@Transactional(readOnly = true)
	public AuditoriaEventoPage consultarAuditoriaEventos(
			int page,
			int size,
			String sortParam,
			UUID veiculoId,
			Instant inicio,
			Instant fim,
			TipoEventoDto tipoEvento,
			boolean apenasDivergenciasPendentes
	) {
		Pageable pageable = PageRequest.of(
				Math.max(page, 0),
				Math.clamp(size, 1, 100),
				parseSort(sortParam, SORT_FIELDS_AUDITORIA, "registradoEm", Sort.Direction.DESC)
		);
		Specification<LedgerEventoEntity> spec = buildAuditoriaSpec(
				veiculoId, inicio, fim, tipoEvento, apenasDivergenciasPendentes
		);
		Page<LedgerEventoEntity> result = ledgerRepository.findAll(spec, pageable);
		List<EventoLedgerResumo> content = mapEventosComContexto(result.getContent());
		return new AuditoriaEventoPage(
				content,
				new PageMeta(result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages())
		);
	}

	@Transactional(readOnly = true)
	public String exportarAuditoriaCsv(
			UUID veiculoId,
			Instant inicio,
			Instant fim,
			TipoEventoDto tipoEvento,
			boolean apenasDivergenciasPendentes
	) {
		Specification<LedgerEventoEntity> spec = buildAuditoriaSpec(
				veiculoId, inicio, fim, tipoEvento, apenasDivergenciasPendentes
		);
		List<LedgerEventoEntity> entities = ledgerRepository.findAll(
				spec,
				Sort.by(Sort.Direction.DESC, "registradoEm").and(Sort.by(Sort.Direction.DESC, "seq"))
		);
		List<EventoLedgerResumo> eventos = mapEventosComContexto(entities);

		StringBuilder sb = new StringBuilder();
		sb.append("evento_id,veiculo_id,placa,tipo_evento,registrado_em,hodometro,litros,preco_por_litro,valor_total,divergencia_pendente\n");
		for (EventoLedgerResumo e : eventos) {
			sb.append(csvVal(e.eventoId()))
					.append(',').append(csvVal(e.veiculoId()))
					.append(',').append(csvVal(e.placa()))
					.append(',').append(csvVal(e.tipoEvento()))
					.append(',').append(csvVal(e.registradoEm()))
					.append(',').append(csvVal(e.hodometro()))
					.append(',').append(csvVal(e.litros() != null ? e.litros().toPlainString() : ""))
					.append(',').append(csvVal(e.precoPorLitro() != null ? e.precoPorLitro().toPlainString() : ""))
					.append(',').append(csvVal(e.valorTotal() != null ? e.valorTotal().toPlainString() : ""))
					.append(',').append(e.divergenciaPendente())
					.append('\n');
		}
		return sb.toString();
	}

	private List<EventoLedgerResumo> mapEventosComContexto(List<LedgerEventoEntity> entities) {
		if (entities.isEmpty()) {
			return List.of();
		}
		List<UUID> eventoIds = entities.stream().map(LedgerEventoEntity::getId).toList();
		List<UUID> veiculoIds = entities.stream().map(LedgerEventoEntity::getVeiculoId).distinct().toList();

		Map<UUID, String> placasPorVeiculo = new HashMap<>();
		for (VeiculoEntity v : veiculoRepository.findAllById(veiculoIds)) {
			placasPorVeiculo.put(v.getId(), v.getPlaca());
		}

		Map<UUID, List<AlertaAuditoriaEntity>> alertasPorEvento = new HashMap<>();
		for (AlertaAuditoriaEntity alerta : alertaRepository.findDivergenciasPendentesPorEventos(eventoIds)) {
			alertasPorEvento.computeIfAbsent(alerta.getEventoOrigemId(), _ -> new ArrayList<>()).add(alerta);
			if (alerta.getEventoAlvoId() != null && !alerta.getEventoAlvoId().equals(alerta.getEventoOrigemId())) {
				alertasPorEvento.computeIfAbsent(alerta.getEventoAlvoId(), _ -> new ArrayList<>()).add(alerta);
			}
		}

		return entities.stream().map(e -> {
			List<AlertaAuditoriaEntity> alertas = alertasPorEvento.getOrDefault(e.getId(), List.of());
			boolean divergenciaPendente = !alertas.isEmpty();
			String detalheAuditoria = alertas.isEmpty()
					? null
					: alertas.stream().map(AlertaAuditoriaEntity::getDetalhe).distinct().reduce((a, b) -> a + " | " + b).orElse(null);

			BigDecimal litros = e.getMililitros() != null
					? BigDecimal.valueOf(e.getMililitros(), 3).setScale(2, RoundingMode.HALF_UP)
					: null;
			if (e.getMililitros() != null && e.getMililitros() % 10 != 0) {
				litros = BigDecimal.valueOf(e.getMililitros(), 3);
			}
			BigDecimal precoPorLitro = e.getPrecoPorLitroCentavos() != null
					? BigDecimal.valueOf(e.getPrecoPorLitroCentavos(), 2)
					: null;
			BigDecimal valorTotal = e.getValorCentavos() != null
					? BigDecimal.valueOf(e.getValorCentavos(), 2)
					: null;

			return new EventoLedgerResumo(
					e.getId(),
					e.getVeiculoId(),
					TipoEventoDto.valueOf(e.getTipoEvento()),
					e.getRegistradoEm(),
					e.getHodometro(),
					divergenciaPendente,
					placasPorVeiculo.get(e.getVeiculoId()),
					detalheAuditoria,
					e.getEventoReferenciadoId(),
					e.getMotivoRetificacao(),
					e.getOrigemChegada(),
					litros,
					precoPorLitro,
					valorTotal
			);
		}).toList();
	}

	private Specification<LedgerEventoEntity> buildAuditoriaSpec(
			UUID veiculoId,
			Instant inicio,
			Instant fim,
			TipoEventoDto tipoEvento,
			boolean apenasDivergenciasPendentes
	) {
		return (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			predicates.add(cb.notEqual(root.get("tipoEvento"), "DIVERGENCIA_HODOMETRO"));

			if (veiculoId != null) {
				predicates.add(cb.equal(root.get("veiculoId"), veiculoId));
			}
			if (inicio != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("registradoEm"), inicio));
			}
			if (fim != null) {
				predicates.add(cb.lessThanOrEqualTo(root.get("registradoEm"), fim));
			}
			if (tipoEvento != null) {
				predicates.add(cb.equal(root.get("tipoEvento"), tipoEvento.name()));
			}
			if (apenasDivergenciasPendentes && query != null) {
				Subquery<UUID> sub = query.subquery(UUID.class);
				Root<AlertaAuditoriaEntity> alertaRoot = sub.from(AlertaAuditoriaEntity.class);
				sub.select(alertaRoot.get("id"));
				Predicate pNaoResolvido = cb.isFalse(alertaRoot.get("resolvido"));
				Predicate pTipo = alertaRoot.get("tipoAlerta").in(
						"DIVERGENCIA_HODOMETRO",
						"DISCREPANCIA_ARITMETICA_ABASTECIMENTO"
				);
				Predicate pLink = cb.or(
						cb.equal(alertaRoot.get("eventoOrigemId"), root.get("id")),
						cb.equal(alertaRoot.get("eventoAlvoId"), root.get("id"))
				);
				sub.where(cb.and(pNaoResolvido, pTipo, pLink));
				predicates.add(cb.exists(sub));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

	private Sort parseSort(String sortParam, Set<String> allowedFields, String defaultField, Sort.Direction defaultDir) {
		if (sortParam == null || sortParam.isBlank()) {
			return Sort.by(defaultDir, defaultField);
		}
		String[] parts = sortParam.split(",");
		String field = parts[0].trim();
		if (!allowedFields.contains(field)) {
			throw new IllegalArgumentException("Campo de ordenação não suportado: " + field);
		}
		Sort.Direction dir = defaultDir;
		if (parts.length > 1) {
			String rawDir = parts[1].trim().toUpperCase(Locale.ROOT);
			dir = "ASC".equals(rawDir) ? Sort.Direction.ASC : Sort.Direction.DESC;
		}
		return Sort.by(dir, field);
	}

	private VeiculoGestaoResponse toVeiculoResponse(VeiculoEntity v) {
		return new VeiculoGestaoResponse(
				v.getId(),
				v.getPlaca(),
				v.getModelo(),
				v.getSetor(),
				v.getStatus(),
				"/v/" + v.getId()
		);
	}

	private CondutorResponse toCondutorResponse(CondutorEntity c) {
		return new CondutorResponse(
				c.getId(),
				c.getNome(),
				c.getMatriculaCorporativa(),
				c.getValidadeCnh(),
				c.isHabilitado()
		);
	}

	private UUID deriveSetorId(String setor) {
		return UUID.nameUUIDFromBytes(setor.trim().toLowerCase(Locale.ROOT).getBytes(StandardCharsets.UTF_8));
	}

	private String csvVal(Object val) {
		if (val == null) {
			return "";
		}
		String str = val.toString();
		if (str.contains(",") || str.contains("\"") || str.contains("\n") || str.contains("\r")) {
			return "\"" + str.replace("\"", "\"\"") + "\"";
		}
		return str;
	}
}
