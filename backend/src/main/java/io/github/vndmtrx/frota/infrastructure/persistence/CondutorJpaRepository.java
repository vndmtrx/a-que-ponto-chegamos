package io.github.vndmtrx.frota.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CondutorJpaRepository extends JpaRepository<CondutorEntity, UUID> {

	List<CondutorEntity> findByHabilitadoTrueOrderByNomeAsc();

	Optional<CondutorEntity> findByMatriculaCorporativa(String matriculaCorporativa);
}
