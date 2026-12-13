package kz.studentjobs.config;

import kz.studentjobs.client.HrEligibilityClient;
import kz.studentjobs.domain.ApplicationEligibilityPort;
import kz.studentjobs.handler.CorrelationFilter;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration
public class DownstreamConfig {

    @Bean
    public ApplicationEligibilityPort applicationEligibilityPort(
            RestClient.Builder builder, DownstreamProperties properties) {
        // Boot's injected builder includes Micrometer observations.
        return new HrEligibilityClient(downstream(builder, properties));
    }

    public static RestClient downstream(RestClient.Builder builder, DownstreamProperties props) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.timeout());
        factory.setReadTimeout(props.timeout());

        return builder
                .baseUrl(props.baseUrl().toString())
                .requestFactory(factory)
                .requestInterceptor((req, body, execution) -> {
                    req.getHeaders().set(CorrelationFilter.HEADER, CorrelationFilter.correlation());
                    return execution.execute(req, body);
                })
                .build();
    }
}
