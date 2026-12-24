package io.github.vndmtrx.frota.application;

import io.github.vndmtrx.frota.api.dto.DomainErrorCode;
import io.github.vndmtrx.frota.api.dto.HateoasLinkDto;
import io.github.vndmtrx.frota.api.dto.VeiculoEstadoResponse;
import io.github.vndmtrx.frota.domain.EventoLedger;
import io.github.vndmtrx.frota.domain.Hodometro;
import io.github.vndmtrx.frota.domain.LivroDeBordo;
import io.github.vndmtrx.frota.infrastructure.persistence.LedgerEventoJpaRepository;
import io.github.vndmtrx.frota.infrastructure.persistence.VeiculoEntity;
import io.github.vndmtrx.frota.infrastructure.persistence.VeiculoJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class VeiculoConsultaService {

	private final VeiculoJpaRepository veiculoRepository;
	private final LedgerEventoJpaRepository ledgerRepository;
	private final LedgerMapper ledgerMapper;

	public VeiculoConsultaService(
			VeiculoJpaRepository veiculoRepository,
			LedgerEventoJpaRepository ledgerRepository,
			LedgerMapper ledgerMapper
	) {
		this.veiculoRepository = veiculoRepository;
		this.ledgerRepository = ledgerRepository;
		this.ledgerMapper = ledgerMapper;
	}

	@Transactional(readOnly = true)
	public VeiculoEstadoResponse consultarEstado(UUID veiculoId) {
		VeiculoEntity veiculo = veiculoRepository.findById(veiculoId)
				.orElseThrow(() -> new ResourceNotFoundException(
						DomainErrorCode.VEICULO_NAO_ENCONTRADO,
						"Veículo não encontrado para o identificador informado."
				));

		List<EventoLedger> historico = ledgerRepository.findByVeiculoIdOrderBySeqAsc(veiculoId)
				.stream()
				.map(e -> ledgerMapper.toDomain(e, veiculo.getSetorId()))
				.toList();

		LivroDeBordo livro = LivroDeBordo.reconstituir(
				veiculo.getId(),
				veiculo.isAtivo(),
				new Hodometro(veiculo.getHodometroInicial()),
				historico
		);

		Map<String, HateoasLinkDto> links = buildLinks(veiculo.getId(), veiculo.isAtivo(), livro.isViagemEmAndamento());

		return new VeiculoEstadoResponse(
				veiculo.getId(),
				veiculo.getPlaca(),
				veiculo.getModelo(),
				veiculo.getSetor(),
				veiculo.getStatus(),
				livro.isViagemEmAndamento(),
				livro.getUltimoHodometroEfetivo().km(),
				links
		);
	}

	private Map<String, HateoasLinkDto> buildLinks(UUID veiculoId, boolean ativo, boolean viagemAberta) {
		String base = "/api/v1/veiculos/" + veiculoId;
		Map<String, HateoasLinkDto> links = new LinkedHashMap<>();
		links.put("self", new HateoasLinkDto(base, "GET"));
		if (!ativo) {
			return links;
		}
		if (viagemAberta) {
			links.put("registrar-chegada", new HateoasLinkDto(base + "/chegadas", "POST"));
		}
		links.put("registrar-saida", new HateoasLinkDto(base + "/saidas", "POST"));
		links.put("registrar-abastecimento", new HateoasLinkDto(base + "/abastecimentos", "POST"));
		links.put("registrar-pedagio", new HateoasLinkDto(base + "/pedagios", "POST"));
		return links;
	}
}
