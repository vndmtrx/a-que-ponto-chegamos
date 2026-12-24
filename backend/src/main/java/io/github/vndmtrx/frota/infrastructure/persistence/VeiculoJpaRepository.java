package io.github.vndmtrx.frota.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface VeiculoJpaRepository extends JpaRepository<VeiculoEntity, UUID> {

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("SELECT v FROM VeiculoEntity v WHERE v.id = :id")
	Optional<VeiculoEntity> findByIdForUpdate(@Param("id") UUID id);

	Optional<VeiculoEntity> findByPlacaIgnoreCase(String placa);
}
