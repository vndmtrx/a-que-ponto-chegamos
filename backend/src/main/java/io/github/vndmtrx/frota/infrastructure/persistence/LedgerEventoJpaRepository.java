package io.github.vndmtrx.frota.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LedgerEventoJpaRepository
		extends JpaRepository<LedgerEventoEntity, UUID>, JpaSpecificationExecutor<LedgerEventoEntity> {

	List<LedgerEventoEntity> findByVeiculoIdOrderBySeqAsc(UUID veiculoId);

	Optional<LedgerEventoEntity> findTopByVeiculoIdAndTipoEventoOrderBySeqDesc(UUID veiculoId, String tipoEvento);
}
