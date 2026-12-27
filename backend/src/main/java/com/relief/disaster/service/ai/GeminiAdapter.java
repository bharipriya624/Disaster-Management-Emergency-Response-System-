package com.relief.disaster.service.ai;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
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
@Qualifier("geminiAdapter")
public class GeminiAdapter implements IAIService {

    private static final String PROVIDER = "GEMINI";

    private final RestClient restClient;
    private final JsonMapper jsonMapper;
    private final String apiKey;
    private final String model;

    public GeminiAdapter(
            JsonMapper jsonMapper,
            @Value("${app.ai.gemini.base-url:https://generativelanguage.googleapis.com/v1beta}") String baseUrl,
            @Value("${app.ai.gemini.api-key:}") String apiKey,
            @Value("${app.ai.gemini.model:gemini-2.0-flash}") String model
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
        String text = generateContent(AiPromptSupport.buildCyclonePrompt(input));
        return AiPromptSupport.parseForecastJson(jsonMapper, text, PROVIDER);
    }

    @Override
    public String answerOperationalInsight(String question, OperationalContextSnapshot context) {
        return generateContent(AiPromptSupport.buildInsightsPrompt(question, context));
    }

    private String generateContent(String prompt) {
        Map<String, Object> payload = Map.of(
                "contents", List.of(
                        Map.of("parts", List.of(Map.of("text", prompt)))
                )
        );

        JsonNode response;
        try {
            response = restClient.post()
                    .uri(uriBuilder -> uriBuilder
                            .path("/models/{model}:generateContent")
                            .queryParam("key", apiKey)
                            .build(model))
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException ex) {
            throw new IllegalStateException("Gemini API request failed with HTTP status " + ex.getStatusCode().value());
        } catch (RestClientException ex) {
            throw new IllegalStateException("Gemini API request failed (" + ex.getClass().getSimpleName() + ")");
        }

        if (response == null) {
            throw new IllegalStateException("Empty response from Gemini API");
        }
        String text = response.path("candidates").path(0).path("content").path("parts").path(0).path("text").asString("");
        if (text.isBlank()) {
            throw new IllegalStateException("Gemini API returned no text content");
        }
        return text;
    }
}
