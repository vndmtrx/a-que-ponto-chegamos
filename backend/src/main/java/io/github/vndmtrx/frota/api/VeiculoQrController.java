package io.github.vndmtrx.frota.api;

import io.github.vndmtrx.frota.api.dto.VeiculoEstadoResponse;
import io.github.vndmtrx.frota.application.VeiculoConsultaService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/veiculos")
public class VeiculoQrController {

	private final VeiculoConsultaService veiculoConsultaService;

	public VeiculoQrController(VeiculoConsultaService veiculoConsultaService) {
		this.veiculoConsultaService = veiculoConsultaService;
	}

	@GetMapping(value = "/{veiculoId}", produces = {"application/hal+json", "application/json"})
	public ResponseEntity<VeiculoEstadoResponse> consultarEstado(@PathVariable UUID veiculoId) {
		return ResponseEntity.ok(veiculoConsultaService.consultarEstado(veiculoId));
	}
}
