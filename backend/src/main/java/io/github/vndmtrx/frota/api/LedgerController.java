package io.github.vndmtrx.frota.api;

import io.github.vndmtrx.frota.api.dto.AbastecimentoRegistradoResponse;
import io.github.vndmtrx.frota.api.dto.ChegadaRegistradaResponse;
import io.github.vndmtrx.frota.api.dto.EventoLedgerResumo;
import io.github.vndmtrx.frota.api.dto.RegistrarAbastecimentoRequest;
import io.github.vndmtrx.frota.api.dto.RegistrarChegadaRequest;
import io.github.vndmtrx.frota.api.dto.RegistrarPedagioRequest;
import io.github.vndmtrx.frota.api.dto.RegistrarSaidaRequest;
import io.github.vndmtrx.frota.api.dto.SaidaRegistradaResponse;
import io.github.vndmtrx.frota.application.LedgerApplicationService;
import io.github.vndmtrx.frota.security.AuthenticatedUser;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/veiculos/{veiculoId}")
public class LedgerController {

	private final LedgerApplicationService ledgerApplicationService;

	public LedgerController(LedgerApplicationService ledgerApplicationService) {
		this.ledgerApplicationService = ledgerApplicationService;
	}

	@PostMapping("/saidas")
	public ResponseEntity<SaidaRegistradaResponse> registrarSaida(
			@PathVariable UUID veiculoId,
			@RequestHeader("Idempotency-Key") String idempotencyKey,
			@Valid @RequestBody RegistrarSaidaRequest request,
			@AuthenticationPrincipal AuthenticatedUser autor
	) {
		SaidaRegistradaResponse response = ledgerApplicationService.registrarSaida(veiculoId, idempotencyKey, request, autor);
		return ResponseEntity.status(HttpStatus.CREATED).body(response);
	}

	@PostMapping("/chegadas")
	public ResponseEntity<ChegadaRegistradaResponse> registrarChegada(
			@PathVariable UUID veiculoId,
			@RequestHeader("Idempotency-Key") String idempotencyKey,
			@Valid @RequestBody RegistrarChegadaRequest request,
			@AuthenticationPrincipal AuthenticatedUser autor
	) {
		ChegadaRegistradaResponse response = ledgerApplicationService.registrarChegada(veiculoId, idempotencyKey, request, autor);
		return ResponseEntity.status(HttpStatus.CREATED).body(response);
	}

	@PostMapping("/abastecimentos")
	public ResponseEntity<AbastecimentoRegistradoResponse> registrarAbastecimento(
			@PathVariable UUID veiculoId,
			@RequestHeader("Idempotency-Key") String idempotencyKey,
			@Valid @RequestBody RegistrarAbastecimentoRequest request,
			@AuthenticationPrincipal AuthenticatedUser autor
	) {
		AbastecimentoRegistradoResponse response = ledgerApplicationService.registrarAbastecimento(veiculoId, idempotencyKey, request, autor);
		return ResponseEntity.status(HttpStatus.CREATED).body(response);
	}

	@PostMapping("/pedagios")
	public ResponseEntity<EventoLedgerResumo> registrarPedagio(
			@PathVariable UUID veiculoId,
			@RequestHeader("Idempotency-Key") String idempotencyKey,
			@Valid @RequestBody RegistrarPedagioRequest request,
			@AuthenticationPrincipal AuthenticatedUser autor
	) {
		EventoLedgerResumo response = ledgerApplicationService.registrarPedagio(veiculoId, idempotencyKey, request, autor);
		return ResponseEntity.status(HttpStatus.CREATED).body(response);
	}
}
