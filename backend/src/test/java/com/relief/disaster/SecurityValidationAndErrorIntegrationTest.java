package com.relief.disaster;

import com.relief.disaster.config.CycloneForecastScheduler;
import com.relief.disaster.dto.cyclone.CycloneDtos.CyclonePredictionResponse;
import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.Role;
import com.relief.disaster.repository.UserRepository;
import com.relief.disaster.service.AnalyticsService;
import com.relief.disaster.service.CyclonePredictionService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class SecurityValidationAndErrorIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired(required = false)
    private CycloneForecastScheduler schedulerBean;

    @MockitoSpyBean
    private AnalyticsService analyticsService;

    @Test
    void validatesDtosPathParamsHttpErrorsExceptionsAndActuatorRbac() throws Exception {
        String authorityToken = ensureAuthorityAndLogin("sec-auth@relief.org");
        String citizenToken = registerCitizenAndLogin("sec-citizen@relief.org");

        // 1. RegisterEvacueeRequest missing required age -> 400 with validationErrors.age
        mockMvc.perform(post("/api/shelters/1/evacuees")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Missing Age Evacuee",
                                  "urgency": "HIGH"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.validationErrors.age").value("Age is required"));

        // 2. @Positive path param violation -> 400
        mockMvc.perform(get("/api/disasters/0")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"));

        mockMvc.perform(get("/api/ai/cyclone-prediction/-5")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Validation failed"));

        // 3. MethodArgumentTypeMismatchException -> 400
        mockMvc.perform(get("/api/disasters/not-a-number")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Invalid value for parameter 'id'")));

        // 4. HttpRequestMethodNotSupportedException -> 405
        mockMvc.perform(delete("/api/disasters")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(jsonPath("$.message").value(containsString("DELETE")));

        // 5. NoResourceFoundException -> 404
        mockMvc.perform(get("/api/non-existent-endpoint")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value(containsString("Resource not found")));

        // 6. DataIntegrityViolationException -> 409 without leaking SQL details
        doThrow(new DataIntegrityViolationException("could not execute statement; SQL [insert into uk_secret_constraint]"))
                .when(analyticsService).getOperationalSummary();
        mockMvc.perform(get("/api/analytics/summary")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Operation conflicts with existing data or database constraint"))
                .andExpect(content().string(not(containsString("uk_secret_constraint"))));

        // 7. Generic 500 handler -> 500 without leaking internal exception message
        doThrow(new RuntimeException("INTERNAL_DB_PASSWORD_LEAK_12345"))
                .when(analyticsService).getOperationalSummary();
        mockMvc.perform(get("/api/analytics/summary")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.message").value("An unexpected internal error occurred"))
                .andExpect(content().string(not(containsString("INTERNAL_DB_PASSWORD_LEAK_12345"))));

        // 8. Actuator RBAC: /actuator/health is public; /actuator/info requires AUTHORITY
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/actuator/info"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/info")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/actuator/info")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk());

        // Scheduler bean is disabled in test properties
        assertThat(schedulerBean).isNull();
    }

    @Test
    void cycloneForecastSchedulerScansAllConfiguredRegionsAndIsolatesFailures() {
        CyclonePredictionService predictionService = mock(CyclonePredictionService.class);
        when(predictionService.runScheduledCoastalScan("East Coast - Bay of Bengal"))
                .thenThrow(new RuntimeException("Simulated transient weather outage"));
        when(predictionService.runScheduledCoastalScan("West Coast"))
                .thenReturn(new CyclonePredictionResponse(
                        99L, "West Coast", 28.5, 1004.0, 55.0, 78.0, 5, 35,
                        "TROPICAL_DEPRESSION", "2026-12-28 to 2026-12-29",
                        List.of("West Coast - Coastal Belt"), "Low risk",
                        150, 450, 900, 52, "HEURISTIC_METEOROLOGICAL_ENGINE",
                        false, true, Instant.now()
                ));

        CycloneForecastScheduler scheduler = new CycloneForecastScheduler(
                predictionService,
                "East Coast - Bay of Bengal, , West Coast"
        );
        scheduler.runScheduledCoastalScans();

        verify(predictionService).runScheduledCoastalScan("East Coast - Bay of Bengal");
        verify(predictionService).runScheduledCoastalScan("West Coast");
    }

    private String ensureAuthorityAndLogin(String email) throws Exception {
        if (!userRepository.existsByEmailIgnoreCase(email)) {
            User authority = new User();
            authority.setName("Security Auth");
            authority.setEmail(email);
            authority.setPasswordHash(passwordEncoder.encode("Password123"));
            authority.setRole(Role.AUTHORITY);
            userRepository.save(authority);
        }
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"Password123"}
                                """.formatted(email)))
                .andExpect(status().isOk())
                .andReturn();
        return jsonMapper.readTree(result.getResponse().getContentAsString()).path("token").asString();
    }

    private String registerCitizenAndLogin(String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Sec Citizen","email":"%s","password":"Password123","role":"CITIZEN"}
                                """.formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        return jsonMapper.readTree(result.getResponse().getContentAsString()).path("token").asString();
    }
}
