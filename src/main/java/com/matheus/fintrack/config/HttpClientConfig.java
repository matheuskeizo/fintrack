package com.matheus.fintrack.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
@EnableConfigurationProperties(ProvedoresProperties.class)
public class HttpClientConfig {

    @Bean
    RestClient brapiRestClient(ProvedoresProperties propriedades) {
        ProvedoresProperties.Brapi brapi = propriedades.brapi();
        return RestClient.builder()
                .baseUrl(brapi.baseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + brapi.token())
                .requestFactory(criarRequestFactory(brapi.timeout()))
                .build();
    }

    @Bean
    RestClient awesomeApiRestClient(ProvedoresProperties propriedades) {
        ProvedoresProperties.AwesomeApi awesomeApi = propriedades.awesomeApi();
        return RestClient.builder()
                .baseUrl(awesomeApi.baseUrl())
                .requestFactory(criarRequestFactory(awesomeApi.timeout()))
                .build();
    }

    @Bean
    RestClient bcbRestClient(ProvedoresProperties propriedades) {
        ProvedoresProperties.Bcb bcb = propriedades.bcb();
        return RestClient.builder()
                .baseUrl(bcb.baseUrl())
                .requestFactory(criarRequestFactory(bcb.timeout()))
                .build();
    }

    private ClientHttpRequestFactory criarRequestFactory(Duration timeout) {
        HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(timeout)
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(timeout);
        return factory;
    }
}
