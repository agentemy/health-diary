package com.example.healthdiary.integrations;

import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
class ProviderHttp {
    private final ObjectMapper json;
    private final HttpClient http = HttpClient.newBuilder()
        .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofSeconds(6)).build();

    ProviderHttp(ObjectMapper json) {
        this.json = json;
    }

    JsonNode send(HttpRequest.Builder request) {
        try {
            var response=http.send(request.timeout(Duration.ofSeconds(25)).build(), HttpResponse.BodyHandlers.ofString());
            if (response.statusCode()==429) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
            if (response.statusCode()/100!=2) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
            return json.readTree(response.body());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        } catch (java.io.IOException | tools.jackson.core.JacksonException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        }
    }

}
