package by.shved.apigatewayadv.config;

import by.shved.apigatewayadv.config.property.ServiceProperty;
import io.netty.channel.ChannelOption;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

import java.time.Duration;

@Configuration
public class WebClientConfig {
    @Bean
    public WebClient.Builder webClientBuilder() {
        return WebClient.builder();
    }

    @Bean
    public WebClient userWebClient(WebClient.Builder builder, ServiceProperty properties) {
        return createWebClient(builder, properties.user().baseUrl());
    }

    @Bean
    public WebClient authenticationWebClient(WebClient.Builder builder, ServiceProperty properties) {
        return createWebClient(builder, properties.authentication().baseUrl());
    }

    private WebClient createWebClient(WebClient.Builder builder, String baseUrl) {
        HttpClient httpClient = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 2000)
                .responseTimeout(Duration.ofSeconds(3));

        return builder.clone()
                .baseUrl(baseUrl)
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }
}