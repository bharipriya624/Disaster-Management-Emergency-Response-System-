package com.relief.disaster.service.ai;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

@Service
@Primary
public class RoutingAiService implements IAIService {

    private static final Logger log = LoggerFactory.getLogger(RoutingAiService.class);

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
        return resolveOrderedProviders().getFirst().getProviderName();
    }

    @Override
    public boolean isConfigured() {
        return true;
    }

    @Override
    public CycloneForecastResult predictCyclone(CycloneAnalysisInput input) {
        for (IAIService provider : resolveOrderedProviders()) {
            if (!provider.isConfigured()) {
                continue;
            }
            try {
                return provider.predictCyclone(input);
            } catch (Exception ex) {
                log.warn("AI provider {} failed during cyclone prediction ({}); falling back to next provider.",
                        provider.getProviderName(), ex.getMessage());
            }
        }
        return heuristicAiService.predictCyclone(input);
    }

    @Override
    public String answerOperationalInsight(String question, OperationalContextSnapshot context) {
        for (IAIService provider : resolveOrderedProviders()) {
            if (!provider.isConfigured()) {
                continue;
            }
            try {
                return provider.answerOperationalInsight(question, context);
            } catch (Exception ex) {
                log.warn("AI provider {} failed during insight generation ({}); falling back to next provider.",
                        provider.getProviderName(), ex.getMessage());
            }
        }
        return heuristicAiService.answerOperationalInsight(question, context);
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
