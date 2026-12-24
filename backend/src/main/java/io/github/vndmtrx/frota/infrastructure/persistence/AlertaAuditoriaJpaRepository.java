package io.github.vndmtrx.frota.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

public interface AlertaAuditoriaJpaRepository extends JpaRepository<AlertaAuditoriaEntity, UUID> {

	@Query("""
			SELECT a FROM AlertaAuditoriaEntity a
			WHERE a.resolvido = false
			  AND (a.eventoOrigemId = :eventoId OR a.eventoAlvoId = :eventoId)
			""")
	List<AlertaAuditoriaEntity> findNaoResolvidosPorEvento(@Param("eventoId") UUID eventoId);

	@Query("""
			SELECT a FROM AlertaAuditoriaEntity a
			WHERE a.resolvido = false
			  AND a.tipoAlerta IN ('DIVERGENCIA_HODOMETRO', 'DISCREPANCIA_ARITMETICA_ABASTECIMENTO')
			  AND (a.eventoOrigemId IN :eventoIds OR a.eventoAlvoId IN :eventoIds)
			""")
	List<AlertaAuditoriaEntity> findDivergenciasPendentesPorEventos(@Param("eventoIds") Collection<UUID> eventoIds);
}
