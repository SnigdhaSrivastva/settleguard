package com.snigdha.payments.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RabbitMQ topology for customer notifications:
 * <pre>
 *   payments.notifications (topic) --payment.#--> payments.notifications.email
 *                                                     | rejected after retries
 *                                                     v
 *   payments.notifications.dlx (direct) ---------> payments.notifications.email.dlq
 * </pre>
 */
@Configuration
public class RabbitConfig {

    @Value("${app.rabbit.exchange}")
    private String exchange;

    @Value("${app.rabbit.notification-queue}")
    private String queue;

    @Bean
    public TopicExchange notificationsExchange() {
        return new TopicExchange(exchange, true, false);
    }

    @Bean
    public DirectExchange deadLetterExchange() {
        return new DirectExchange(exchange + ".dlx", true, false);
    }

    @Bean
    public Queue notificationQueue() {
        return QueueBuilder.durable(queue)
                .deadLetterExchange(exchange + ".dlx")
                .deadLetterRoutingKey(queue + ".dlq")
                .build();
    }

    @Bean
    public Queue deadLetterQueue() {
        return QueueBuilder.durable(queue + ".dlq").build();
    }

    @Bean
    public Binding notificationBinding() {
        return BindingBuilder.bind(notificationQueue()).to(notificationsExchange()).with("payment.#");
    }

    @Bean
    public Binding deadLetterBinding() {
        return BindingBuilder.bind(deadLetterQueue()).to(deadLetterExchange()).with(queue + ".dlq");
    }

    /** Messages are sent and received as JSON instead of Java serialization. */
    @Bean
    public MessageConverter jsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }
}
