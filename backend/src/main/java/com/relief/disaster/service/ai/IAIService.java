package com.relief.disaster.service.ai;

public interface IAIService {

    record InsightAnswer(String answer, String providerUsed) {
    }

    String getProviderName();

    boolean isConfigured();

    CycloneForecastResult predictCyclone(CycloneAnalysisInput input);

    String answerOperationalInsight(String question, OperationalContextSnapshot context);

    default InsightAnswer answerOperationalInsightWithMetadata(String question, OperationalContextSnapshot context) {
        return new InsightAnswer(answerOperationalInsight(question, context), getProviderName());
    }
}
