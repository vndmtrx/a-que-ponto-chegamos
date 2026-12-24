package io.github.vndmtrx.frota.infrastructure.messaging;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import tools.jackson.databind.json.JsonMapper;

@Configuration
public class RabbitMqConfig {

	public static final String EXCHANGE_ALERTAS = "frota.alertas.exchange";
	public static final String QUEUE_ALERTAS = "frota.alertas.queue";
	public static final String ROUTING_KEY_ALERTAS = "frota.alertas.routing";
	public static final String DLX_ALERTAS = "frota.alertas.dlx";
	public static final String DLQ_ALERTAS = "frota.alertas.dlq";

	@Bean
	public DirectExchange alertasExchange() {
		return new DirectExchange(EXCHANGE_ALERTAS, true, false);
	}

	@Bean
	public DirectExchange alertasDlx() {
		return new DirectExchange(DLX_ALERTAS, true, false);
	}

	@Bean
	public Queue alertasQueue() {
		return QueueBuilder.durable(QUEUE_ALERTAS)
				.withArgument("x-dead-letter-exchange", DLX_ALERTAS)
				.withArgument("x-dead-letter-routing-key", DLQ_ALERTAS)
				.build();
	}

	@Bean
	public Queue alertasDlq() {
		return QueueBuilder.durable(DLQ_ALERTAS).build();
	}

	@Bean
	public Binding alertasBinding(Queue alertasQueue, DirectExchange alertasExchange) {
		return BindingBuilder.bind(alertasQueue).to(alertasExchange).with(ROUTING_KEY_ALERTAS);
	}

	@Bean
	public Binding alertasDlqBinding(Queue alertasDlq, DirectExchange alertasDlx) {
		return BindingBuilder.bind(alertasDlq).to(alertasDlx).with(DLQ_ALERTAS);
	}

	@Bean
	public MessageConverter jacksonJsonMessageConverter(JsonMapper jsonMapper) {
		return new JacksonJsonMessageConverter(jsonMapper);
	}
}
