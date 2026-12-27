package com.relief.disaster.service.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

@Service
@Primary
public class RoutingAiService implements IAIService {

    private static final Logger log = LoggerFactory.getLogger(RoutingAiService.class);
    private static final Pattern SECRET_PARAM_PATTERN =
            Pattern.compile("([?&](?:key|appid|api_key|token|secret)=)[^&\\s\"']+", Pattern.CASE_INSENSITIVE);

    private final IAIService geminiAdapter;
    private final IAIService groqAdapter;
    private final IAIService heuristicAiService;
    private final String preferredProvider;

    public RoutingAiService(
            @Qualifier("geminiAdapter") IAIService geminiAdapter,
            @Qualifier("groqAdapter") IAIService groqAdapter,
            @Qualifier("heuristicAiService") IAIService heuristicAiService,
            @Value("${app.ai.provider:auto}") String preferredProvider
    ) {
        this.geminiAdapter = geminiAdapter;
        this.groqAdapter = groqAdapter;
        this.heuristicAiService = heuristicAiService;
        this.preferredProvider = preferredProvider == null ? "auto" : preferredProvider.trim().toLowerCase();
    }

    @Override
    public String getProviderName() {
        return resolveOrderedProviders().stream()
                .filter(IAIService::isConfigured)
                .findFirst()
                .map(IAIService::getProviderName)
                .orElseGet(heuristicAiService::getProviderName);
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public CycloneForecastResult predictCyclone(CycloneAnalysisInput input) {
        return executeWithFallback(
                "cyclone prediction",
                provider -> provider.predictCyclone(input),
                () -> heuristicAiService.predictCyclone(input)
        );
    }

    @Override
    public String answerOperationalInsight(String question, OperationalContextSnapshot context) {
        return answerOperationalInsightWithMetadata(question, context).answer();
    }

    @Override
    public InsightAnswer answerOperationalInsightWithMetadata(String question, OperationalContextSnapshot context) {
        return executeWithFallback(
                "insight generation",
                provider -> new InsightAnswer(provider.answerOperationalInsight(question, context), provider.getProviderName()),
                () -> new InsightAnswer(
                        heuristicAiService.answerOperationalInsight(question, context),
                        heuristicAiService.getProviderName()
                )
        );
    }

    private <T> T executeWithFallback(
            String operation,
            Function<IAIService, T> invocation,
            java.util.function.Supplier<T> heuristicFallback
    ) {
        for (IAIService provider : resolveOrderedProviders()) {
            if (!provider.isConfigured()) {
                continue;
            }
            try {
                return invocation.apply(provider);
            } catch (Exception ex) {
                log.warn("AI provider {} failed during {} ({}); falling back to next provider.",
                        provider.getProviderName(), operation, sanitizeExceptionMessage(ex));
            }
        }
        return heuristicFallback.get();
    }

    private static String sanitizeExceptionMessage(Exception ex) {
        String message = ex.getMessage();
        if (message == null || message.isBlank()) {
            return ex.getClass().getSimpleName();
        }
        return SECRET_PARAM_PATTERN.matcher(message).replaceAll("$1***");
    }

    private List<IAIService> resolveOrderedProviders() {
        List<IAIService> ordered = new ArrayList<>();
        switch (preferredProvider) {
            case "gemini" -> {
                ordered.add(geminiAdapter);
                ordered.add(groqAdapter);
                ordered.add(heuristicAiService);
            }
            case "groq" -> {
                ordered.add(groqAdapter);
                ordered.add(geminiAdapter);
                ordered.add(heuristicAiService);
            }
            case "heuristic" -> ordered.add(heuristicAiService);
            default -> {
                ordered.add(geminiAdapter);
                ordered.add(groqAdapter);
                ordered.add(heuristicAiService);
            }
        }
        return ordered;
    }
}
