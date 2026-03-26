package com.nikshet.ab.event.config

import com.nikshet.ab.proto.SchemaValidationServiceGrpc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.grpc.client.GrpcChannelFactory

@Configuration
class EventsClientConfig {
    @Bean
    fun eventsClientService(channelFactory: GrpcChannelFactory): SchemaValidationServiceGrpc.SchemaValidationServiceBlockingStub =
        SchemaValidationServiceGrpc.newBlockingStub(channelFactory.createChannel("events-service"))
}
