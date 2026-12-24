package io.github.vndmtrx.frota.infrastructure.messaging;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
public class AlertaAuditoriaPublisher {

	private static final Logger log = LoggerFactory.getLogger(AlertaAuditoriaPublisher.class);

	private final RabbitTemplate rabbitTemplate;

	public AlertaAuditoriaPublisher(RabbitTemplate rabbitTemplate) {
		this.rabbitTemplate = rabbitTemplate;
	}

	@TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
	public void onAlertaCriado(AlertaCriadoEvent event) {
		AlertaNotificacaoMessage msg = event.message();
		try {
			rabbitTemplate.convertAndSend(
					RabbitMqConfig.EXCHANGE_ALERTAS,
					RabbitMqConfig.ROUTING_KEY_ALERTAS,
					msg
			);
		} catch (RuntimeException ex) {
			log.error("Falha ao publicar alerta {} no RabbitMQ (ledger já commitado): {}", msg.alertaId(), ex.getMessage(), ex);
		}
	}
}
