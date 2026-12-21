package com.relief.disaster.service.ai;

public interface IAIService {

    String getProviderName();

    boolean isConfigured();

    CycloneForecastResult predictCyclone(CycloneAnalysisInput input);

    String answerOperationalInsight(String question, OperationalContextSnapshot context);
}
