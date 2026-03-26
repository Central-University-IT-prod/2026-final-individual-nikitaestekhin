package com.nikshet.ab.notification.config

import org.springframework.amqp.core.Binding
import org.springframework.amqp.core.BindingBuilder
import org.springframework.amqp.core.Queue
import org.springframework.amqp.core.TopicExchange
import org.springframework.amqp.rabbit.connection.ConnectionFactory
import org.springframework.amqp.rabbit.core.RabbitTemplate
import org.springframework.amqp.support.converter.JacksonJsonMessageConverter
import org.springframework.amqp.support.converter.MessageConverter
import org.springframework.beans.factory.annotation.Value
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class RabbitMQConfig(
    @Value($$"${notification.rabbitmq.exchange.name:ab.notifications}")
    private val exchangeName: String,
    @Value($$"${notification.rabbitmq.queue.name:ab.notifications.events}")
    private val queueName: String,
) {
    @Bean
    fun queue(): Queue = Queue(queueName, true, false, false)

    @Bean
    fun exchange(): TopicExchange = TopicExchange(exchangeName, true, false)

    @Bean
    fun binding(
        queue: Queue,
        exchange: TopicExchange,
    ): Binding = BindingBuilder.bind(queue).to(exchange).with("#")

    @Bean
    fun messageConverter(): MessageConverter = JacksonJsonMessageConverter()

    @Bean
    fun rabbitTemplate(
        connectionFactory: ConnectionFactory,
        messageConverter: MessageConverter,
    ): RabbitTemplate {
        val template = RabbitTemplate(connectionFactory)
        template.messageConverter = messageConverter
        template.setConfirmCallback { coroutine, ack, cause ->
            if (!ack) {
                println("Message failed to publish: $cause")
            }
        }
        template.setReturnsCallback { returned ->
            println("Message returned: ${returned.message}")
        }
        return template
    }
}
