package kz.studentjobs.client;

import kz.studentjobs.domain.ApplicationEligibilityPort;
import kz.studentjobs.domain.DownstreamRejected;
import kz.studentjobs.domain.DownstreamUnavailable;

import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

/** A single required POST. Do not retry this operation. */
public final class HrEligibilityClient implements ApplicationEligibilityPort {

    private final RestClient client;

    public HrEligibilityClient(RestClient client) {
        this.client = client;
    }

    @Override
    public void checkBeforeSubmit(String businessKey) {
        try {
            var response = client.post()
                    .uri("/eligibility-checks")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new EligibilityRequest(businessKey))
                    .retrieve()
                    .toBodilessEntity();
            if (!response.getStatusCode().is2xxSuccessful()) {
                throw map(response.getStatusCode().value());
            }
        } catch (ResourceAccessException ex) {
            throw new DownstreamUnavailable("downstream unavailable");
        } catch (RestClientResponseException ex) {
            // Never include the downstream body: it could contain personal data.
            throw map(ex.getStatusCode().value());
        }
    }

    private RuntimeException map(int status) {
        if (status == 429 || status >= 500) {
            return new DownstreamUnavailable("downstream unavailable");
        }
        return new DownstreamRejected("downstream rejected the request");
    }

    private record EligibilityRequest(String businessKey) {}
}
