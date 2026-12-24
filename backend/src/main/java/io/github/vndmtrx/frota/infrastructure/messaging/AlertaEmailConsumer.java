package io.github.vndmtrx.frota.infrastructure.messaging;

import io.github.vndmtrx.frota.infrastructure.persistence.AlertaAuditoriaJpaRepository;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;

@Component
public class AlertaEmailConsumer {

	private final JavaMailSender mailSender;
	private final AlertaAuditoriaJpaRepository alertaRepository;
	private final Clock clock;
	private final String fromAddress;

	public AlertaEmailConsumer(
			JavaMailSender mailSender,
			AlertaAuditoriaJpaRepository alertaRepository,
			Clock clock,
			@Value("${frota.mail.from:frota-ledger@frota.local}") String fromAddress
	) {
		this.mailSender = mailSender;
		this.alertaRepository = alertaRepository;
		this.clock = clock;
		this.fromAddress = fromAddress;
	}

	@RabbitListener(queues = RabbitMqConfig.QUEUE_ALERTAS)
	@Transactional
	public void consumirAlerta(AlertaNotificacaoMessage msg) {
		SimpleMailMessage email = new SimpleMailMessage();
		email.setFrom(fromAddress);
		email.setTo(msg.destinatarioEmail());
		email.setSubject(montarAssunto(msg));
		email.setText(montarCorpo(msg));
		mailSender.send(email);

		alertaRepository.findById(msg.alertaId()).ifPresent(alerta -> {
			alerta.setNotificadoEm(clock.instant());
			alertaRepository.save(alerta);
		});
	}

	private String montarAssunto(AlertaNotificacaoMessage msg) {
		return switch (msg.tipoAlerta()) {
			case "FECHAMENTO_AUTOMATICO_VIAGEM" -> "[Frota] Aviso educativo: viagem encerrada automaticamente — " + msg.placa();
			case "DIVERGENCIA_HODOMETRO" -> "[Frota] Auditoria de hodômetro para conferência — " + msg.placa();
			case "DISCREPANCIA_ARITMETICA_ABASTECIMENTO" -> "[Frota] Conferência aritmética de abastecimento — " + msg.placa();
			case "CNH_VENCIDA_EM_TRANSITO" -> "[Frota] Regularização de CNH necessária — " + msg.placa();
			default -> "[Frota] Notificação operacional — " + msg.placa();
		};
	}

	private String montarCorpo(AlertaNotificacaoMessage msg) {
		return """
				Olá,

				Este é um comunicado informativo automático do Livro de Bordo da Frota (%s).

				Tipo: %s
				Detalhes: %s
				Registrado em (UTC): %s

				Caso precise esclarecer ou retificar algum lançamento, entre em contato com o Setor de Gestão da Frota.
				""".formatted(msg.placa(), msg.tipoAlerta(), msg.detalhe(), msg.registradoEm());
	}
}
