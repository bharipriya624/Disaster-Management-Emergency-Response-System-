package com.relief.disaster;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class BackendWorkflowIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Test
    void endToEndAuthCycloneDisasterDistressAndAuditWorkflow() throws Exception {
        // 1. Register AUTHORITY & CITIZEN users
        String authorityToken = registerAndExtractToken(
                "Haripriya B", "authority@relief.org", "Password123", "AUTHORITY"
        );
        String citizenToken = registerAndExtractToken(
                "Ramesh Citizen", "citizen@relief.org", "Password123", "CITIZEN"
        );

        // Duplicate registration should return 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Dup","email":"authority@relief.org","password":"Password123","role":"AUTHORITY"}
                                """))
                .andExpect(status().isConflict());

        // Login with valid credentials
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"authority@relief.org","password":"Password123"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.user.role").value("AUTHORITY"));

        // Protected endpoint without token -> 401
        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());

        // Protected endpoint with token -> 200
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("authority@relief.org"));

        // 2. RBAC check: CITIZEN cannot run cyclone predictions
        mockMvc.perform(post("/api/ai/cyclone-prediction")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "region": "East Coast - Bay of Bengal",
                                  "seaSurfaceTempC": 29.8,
                                  "atmosphericPressureHpa": 982,
                                  "windSpeedKmph": 115,
                                  "humidityPercent": 88,
                                  "forecastHorizonDays": 5
                                }
                                """))
                .andExpect(status().isForbidden());

        // 3. AUTHORITY runs AI cyclone forecast -> triggers early warning rule (>= 75%)
        MvcResult predictionResult = mockMvc.perform(post("/api/ai/cyclone-prediction")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "region": "East Coast - Bay of Bengal",
                                  "seaSurfaceTempC": 29.8,
                                  "atmosphericPressureHpa": 982,
                                  "windSpeedKmph": 115,
                                  "humidityPercent": 88,
                                  "forecastHorizonDays": 5
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.predictionId").isNumber())
                .andExpect(jsonPath("$.earlyWarningTriggered").value(true))
                .andExpect(jsonPath("$.projectedImpactZones").isArray())
                .andReturn();

        JsonNode predictionJson = jsonMapper.readTree(predictionResult.getResponse().getContentAsString());
        assertThat(predictionJson.path("cycloneProbabilityPercent").asInt()).isGreaterThanOrEqualTo(75);

        // Active forecasts visible to citizen
        mockMvc.perform(get("/api/ai/cyclone-prediction/active")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].region").value("East Coast - Bay of Bengal"));

        // Operational insights Q&A
        mockMvc.perform(post("/api/ai/cyclone-prediction/insights")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question": "Which coastal zones face the highest cyclone risk over the next 5 days?"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("East Coast - Bay of Bengal")));

        // 4. CITIZEN submits distress request before incident report
        MvcResult distressResult = mockMvc.perform(post("/api/distress-requests")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "callerName": "Meena Devi",
                                  "contactPhone": "9876543210",
                                  "location": "Ward 14, East Zone",
                                  "description": "Water rising near coastal bridge",
                                  "urgency": "MEDIUM"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.flaggedImmediate").value(false))
                .andReturn();

        long distressId = jsonMapper.readTree(distressResult.getResponse().getContentAsString())
                .path("id").asLong();

        // 5. AUTHORITY reports CRITICAL incident -> flags matching pending distress request + sends alerts
        mockMvc.perform(post("/api/disasters")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Coastal Cyclone & Storm Surge",
                                  "disasterType": "CYCLONE",
                                  "location": "Ward 14, East Zone",
                                  "severity": "CRITICAL",
                                  "description": "High winds and coastal flooding reported"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.severity").value("CRITICAL"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        // Verify pending distress request is now flaggedImmediate=true
        mockMvc.perform(get("/api/distress-requests/" + distressId)
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.flaggedImmediate").value(true));

        // Duplicate active incident in overlapping location -> 409 Conflict
        mockMvc.perform(post("/api/disasters")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "title": "Duplicate Storm Report",
                                  "disasterType": "CYCLONE",
                                  "location": "Ward 14",
                                  "severity": "HIGH",
                                  "description": "Duplicate report test"
                                }
                                """))
                .andExpect(status().isConflict());

        // 6. Notifications & Audit Logs verification
        mockMvc.perform(get("/api/notifications/my-role")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isNotEmpty());

        mockMvc.perform(get("/api/audit-logs")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isNotEmpty());
    }

    private String registerAndExtractToken(String name, String email, String password, String role) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","email":"%s","password":"%s","role":"%s"}
                                """.formatted(name, email, password, role)))
                .andExpect(status().isCreated())
                .andReturn();

        return jsonMapper.readTree(result.getResponse().getContentAsString())
                .path("token")
                .asString();
    }
}
