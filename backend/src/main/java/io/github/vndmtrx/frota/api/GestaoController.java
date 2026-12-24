package io.github.vndmtrx.frota.api;

import io.github.vndmtrx.frota.api.dto.AtualizarCondutorRequest;
import io.github.vndmtrx.frota.api.dto.AtualizarVeiculoRequest;
import io.github.vndmtrx.frota.api.dto.AuditoriaEventoPage;
import io.github.vndmtrx.frota.api.dto.CondutorPage;
import io.github.vndmtrx.frota.api.dto.CondutorResponse;
import io.github.vndmtrx.frota.api.dto.CriarCondutorRequest;
import io.github.vndmtrx.frota.api.dto.CriarVeiculoRequest;
import io.github.vndmtrx.frota.api.dto.EventoLedgerResumo;
import io.github.vndmtrx.frota.api.dto.RegistrarRetificacaoRequest;
import io.github.vndmtrx.frota.api.dto.TipoEventoDto;
import io.github.vndmtrx.frota.api.dto.VeiculoGestaoPage;
import io.github.vndmtrx.frota.api.dto.VeiculoGestaoResponse;
import io.github.vndmtrx.frota.application.GestaoService;
import io.github.vndmtrx.frota.application.LedgerApplicationService;
import io.github.vndmtrx.frota.domain.LivroDeBordo;
import io.github.vndmtrx.frota.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.YearMonth;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/gestao")
public class GestaoController {

	private final GestaoService gestaoService;
	private final LedgerApplicationService ledgerApplicationService;
	private final Clock clock;

	public GestaoController(
			GestaoService gestaoService,
			LedgerApplicationService ledgerApplicationService,
			Clock clock
	) {
		this.gestaoService = gestaoService;
		this.ledgerApplicationService = ledgerApplicationService;
		this.clock = clock;
	}

	@GetMapping("/veiculos")
	public ResponseEntity<VeiculoGestaoPage> listarVeiculos(
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size,
			@RequestParam(defaultValue = "placa,asc") String sort
	) {
		return ResponseEntity.ok(gestaoService.listarVeiculos(page, size, sort));
	}

	@PostMapping("/veiculos")
	public ResponseEntity<VeiculoGestaoResponse> cadastrarVeiculo(@Valid @RequestBody CriarVeiculoRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(gestaoService.cadastrarVeiculo(request));
	}

	@PatchMapping("/veiculos/{veiculoId}")
	public ResponseEntity<VeiculoGestaoResponse> atualizarVeiculo(
			@PathVariable UUID veiculoId,
			@Valid @RequestBody AtualizarVeiculoRequest request
	) {
		return ResponseEntity.ok(gestaoService.atualizarVeiculo(veiculoId, request));
	}

	@GetMapping("/condutores")
	public ResponseEntity<CondutorPage> listarCondutores(
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size
	) {
		return ResponseEntity.ok(gestaoService.listarCondutores(page, size));
	}

	@PostMapping("/condutores")
	public ResponseEntity<CondutorResponse> cadastrarCondutor(@Valid @RequestBody CriarCondutorRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(gestaoService.cadastrarCondutor(request));
	}

	@PatchMapping("/condutores/{condutorId}")
	public ResponseEntity<CondutorResponse> atualizarCondutor(
			@PathVariable UUID condutorId,
			@Valid @RequestBody AtualizarCondutorRequest request
	) {
		return ResponseEntity.ok(gestaoService.atualizarCondutor(condutorId, request));
	}

	@PostMapping("/eventos/{eventoId}/retificacoes")
	public ResponseEntity<EventoLedgerResumo> emitirRetificacao(
			@PathVariable UUID eventoId,
			@RequestHeader("Idempotency-Key") String idempotencyKey,
			@Valid @RequestBody RegistrarRetificacaoRequest request,
			@AuthenticationPrincipal AuthenticatedUser autor
	) {
		EventoLedgerResumo response = ledgerApplicationService.registrarRetificacao(eventoId, idempotencyKey, request, autor);
		return ResponseEntity.status(HttpStatus.CREATED).body(response);
	}

	@GetMapping("/auditoria/eventos")
	public ResponseEntity<AuditoriaEventoPage> consultarAuditoriaEventos(
			@RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "20") int size,
			@RequestParam(defaultValue = "registradoEm,desc") String sort,
			@RequestParam(required = false) UUID veiculoId,
			@RequestParam(required = false) Instant inicio,
			@RequestParam(required = false) Instant fim,
			@RequestParam(required = false) TipoEventoDto tipoEvento,
			@RequestParam(defaultValue = "false") boolean apenasDivergenciasPendentes
	) {
		return ResponseEntity.ok(gestaoService.consultarAuditoriaEventos(
				page, size, sort, veiculoId, inicio, fim, tipoEvento, apenasDivergenciasPendentes
		));
	}

	@GetMapping(value = "/auditoria/eventos/export", produces = "text/csv")
	public ResponseEntity<byte[]> exportarAuditoriaCsv(
			@RequestParam(required = false) UUID veiculoId,
			@RequestParam(required = false) Instant inicio,
			@RequestParam(required = false) Instant fim,
			@RequestParam(required = false) TipoEventoDto tipoEvento,
			@RequestParam(defaultValue = "false") boolean apenasDivergenciasPendentes
	) {
		String csv = gestaoService.exportarAuditoriaCsv(
				veiculoId, inicio, fim, tipoEvento, apenasDivergenciasPendentes
		);
		YearMonth ym = YearMonth.now(clock.withZone(LivroDeBordo.FUSO_PADRAO));
		String filename = "auditoria-frota-" + ym + ".csv";
		return ResponseEntity.ok()
				.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
				.contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
				.body(csv.getBytes(StandardCharsets.UTF_8));
	}
}
