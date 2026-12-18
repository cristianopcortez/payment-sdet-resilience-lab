package com.lab.payments.gateway;

import java.net.http.HttpClient;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class HttpFraudCheckClient implements FraudCheckClient {

    private final RestClient restClient;

    public HttpFraudCheckClient(FraudCheckProperties props) {
        // HttpURLConnection consumes the whole read timeout on a successful keep-alive response.
        // The JDK client applies the timeout as a deadline and returns as soon as the body arrives.
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(props.connectTimeout())
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(props.readTimeout());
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