package com.relief.disaster.service.ai;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Map;

@Service
@Qualifier("groqAdapter")
public class GroqAdapter implements IAIService {

    private static final String PROVIDER = "GROQ";

    private final RestClient restClient;
    private final JsonMapper jsonMapper;
    private final String apiKey;
    private final String model;

    public GroqAdapter(
            JsonMapper jsonMapper,
            @Value("${app.ai.groq.base-url:https://api.groq.com/openai/v1}") String baseUrl,
            @Value("${app.ai.groq.api-key:}") String apiKey,
            @Value("${app.ai.groq.model:llama-3.3-70b-versatile}") String model
    ) {
        this.restClient = AiPromptSupport.createRestClient(baseUrl);
        this.jsonMapper = jsonMapper;
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
    }

    @Override
    public String getProviderName() {
        return PROVIDER;
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    @Override
    public CycloneForecastResult predictCyclone(CycloneAnalysisInput input) {
        String text = chatCompletion(AiPromptSupport.buildCyclonePrompt(input));
        return AiPromptSupport.parseForecastJson(jsonMapper, text, PROVIDER);
    }

    @Override
    public String answerOperationalInsight(String question, OperationalContextSnapshot context) {
        return chatCompletion(AiPromptSupport.buildInsightsPrompt(question, context));
    }

    private String chatCompletion(String prompt) {
        Map<String, Object> payload = Map.of(
                "model", model,
                "temperature", 0.2,
                "messages", List.of(
                        Map.of("role", "user", "content", prompt)
                )
        );

        JsonNode response;
        try {
            response = restClient.post()
                    .uri("/chat/completions")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException ex) {
            throw new IllegalStateException("Groq API request failed with HTTP status " + ex.getStatusCode().value());
        } catch (RestClientException ex) {
            throw new IllegalStateException("Groq API request failed (" + ex.getClass().getSimpleName() + ")");
        }

        if (response == null) {
            throw new IllegalStateException("Empty response from Groq API");
        }
        String text = response.path("choices").path(0).path("message").path("content").asString("");
        if (text.isBlank()) {
            throw new IllegalStateException("Groq API returned no text content");
        }
        return text;
    }
}
