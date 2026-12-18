package com.lab.payments.gateway;

import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class HttpFraudCheckClient implements FraudCheckClient {

    private final RestClient restClient;

    public HttpFraudCheckClient(FraudCheckProperties props) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout((int) props.connectTimeout().toMillis());
        factory.setReadTimeout((int) props.readTimeout().toMillis());
        this.restClient = RestClient.builder().baseUrl(props.baseUrl()).requestFactory(factory).build();
    }

    @Override
    public FraudCheckResult check(FraudCheckRequest request) {
        try {
            FraudCheckResult result = restClient.post()
                    .uri("/fraud/check")
                    .body(request)
                    .retrieve()
                    .body(FraudCheckResult.class);
            if (result == null) {
                throw new FraudCheckUnavailableException("Empty response from fraud service", null);
            }
            return result;
        } catch (RestClientException e) {
            // covers I/O timeouts, connection failures, 4xx/5xx status errors and unparsable bodies
            throw new FraudCheckUnavailableException("Fraud service call failed: " + e.getMessage(), e);
        }
    }
}