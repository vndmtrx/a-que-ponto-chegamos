package io.github.vndmtrx.frota.application;

import io.github.vndmtrx.frota.infrastructure.persistence.CondutorJpaRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class CondutorDesabilitacaoService {

	private final CondutorJpaRepository condutorRepository;

	public CondutorDesabilitacaoService(CondutorJpaRepository condutorRepository) {
		this.condutorRepository = condutorRepository;
	}

	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void desabilitarEmNovaTransacao(UUID condutorId, Instant agora) {
		condutorRepository.findById(condutorId).ifPresent(condutor -> {
			condutor.setHabilitado(false);
			condutor.setAtualizadoEm(agora);
			condutorRepository.save(condutor);
		});
	}
}
