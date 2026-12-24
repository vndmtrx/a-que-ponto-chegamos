package io.github.vndmtrx.frota.infrastructure.persistence;

import org.springframework.data.jpa.repository.JpaRepository;

public interface IdempotencyRegistroJpaRepository extends JpaRepository<IdempotencyRegistroEntity, String> {
}
