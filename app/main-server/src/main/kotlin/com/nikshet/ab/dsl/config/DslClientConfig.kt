package com.nikshet.ab.dsl.config

import com.nikshet.ab.proto.DslServiceGrpc
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.grpc.client.GrpcChannelFactory

@Configuration
class DslClientConfig {
    @Bean
    fun dslClientService(channelFactory: GrpcChannelFactory): DslServiceGrpc.DslServiceBlockingStub =
        DslServiceGrpc.newBlockingStub(channelFactory.createChannel("dsl-service"))
}
