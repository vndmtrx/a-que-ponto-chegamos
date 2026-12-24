package io.github.vndmtrx.frota.api;

import io.github.vndmtrx.frota.api.dto.CondutorPublicoResponse;
import io.github.vndmtrx.frota.application.GestaoService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/condutores")
public class CondutorPublicoController {

	private final GestaoService gestaoService;

	public CondutorPublicoController(GestaoService gestaoService) {
		this.gestaoService = gestaoService;
	}

	@GetMapping
	public ResponseEntity<List<CondutorPublicoResponse>> listarCondutoresHabilitados() {
		return ResponseEntity.ok(gestaoService.listarCondutoresPublicos());
	}
}
