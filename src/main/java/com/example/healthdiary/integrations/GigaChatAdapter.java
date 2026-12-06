package com.example.healthdiary.integrations;

import com.example.healthdiary.ai.api.TextGenerator;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

@Component
class GigaChatAdapter implements TextGenerator {
    private final ProviderHttp http;
    private final ObjectMapper json;
    private final String key, scope, model, oauthUrl, chatUrl;
    private String token;
    private long expires;

    GigaChatAdapter(ProviderHttp http, ObjectMapper json,
            @Value("${GIGACHAT_AUTH_KEY:}") String key,
            @Value("${GIGACHAT_SCOPE:GIGACHAT_API_PERS}") String scope,
            @Value("${GIGACHAT_MODEL:GigaChat-2}") String model,
            @Value("${diary.providers.oauth-url:https://ngw.devices.sberbank.ru:9443/api/v2/oauth}") String oauthUrl,
            @Value("${diary.providers.chat-url:https://api.giga.chat/v1/chat/completions}") String chatUrl) {
        this.http = http;
        this.json = json;
        this.key = key;
        this.scope = scope;
        this.model = model;
        this.oauthUrl = oauthUrl;
        this.chatUrl = chatUrl;
    }

    private synchronized String accessToken() {
        if (key.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        if (token!=null && System.currentTimeMillis()+60000<expires) return token;
        var auth=http.send(HttpRequest.newBuilder(URI.create(oauthUrl))
            .header("Authorization","Basic "+key).header("RqUID",UUID.randomUUID().toString())
            .header("Accept","application/json").header("Content-Type","application/x-www-form-urlencoded")
            .POST(HttpRequest.BodyPublishers.ofString("scope="+URLEncoder.encode(scope,StandardCharsets.UTF_8))));
        String issued=auth.path("access_token").asString("");
        long expiration=auth.path("expires_at").asLong(0);
        // The API documentation shows Unix seconds; accept milliseconds as well.
        if (expiration < 100_000_000_000L) expiration *= 1000;
        if (issued.isBlank() || expiration <= System.currentTimeMillis())
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        token=issued;
        expires=expiration;
        return token;
    }

    @Override
    public String generate(String instruction, String input) {
        var messages=List.of(Map.of("role","system","content",instruction),Map.of("role","user","content",input));
        var answer=http.send(HttpRequest.newBuilder(URI.create(chatUrl))
            .header("Authorization","Bearer "+accessToken()).header("Content-Type","application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("model",model,"messages",messages,"max_tokens",400)))));
        String content=answer.path("choices").path(0).path("message").path("content").asString("").strip();
        if (content.isEmpty()) throw new ResponseStatusException(HttpStatus.BAD_GATEWAY);
        return content;
    }

}
