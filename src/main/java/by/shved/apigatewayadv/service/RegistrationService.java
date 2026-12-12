package by.shved.apigatewayadv.service;

import by.shved.apigatewayadv.dto.registration.RegistrationRequest;
import by.shved.apigatewayadv.dto.registration.RegistrationResponse;
import reactor.core.publisher.Mono;

public interface RegistrationService {
    Mono<RegistrationResponse> register(RegistrationRequest request);
}