package com.relief.disaster;

import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.Role;
import com.relief.disaster.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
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

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void endToEndAuthCycloneDisasterDistressAndAuditWorkflow() throws Exception {
        // 1. Public registration restricts elevated roles -> 403 Forbidden
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Rogue Admin","email":"rogue@relief.org","password":"Password123","role":"AUTHORITY"}
                                """))
                .andExpect(status().isForbidden());

        // Bootstrap initial AUTHORITY directly via repository + PasswordEncoder, then log in
        bootstrapUserIfAbsent("Haripriya B", "authority@relief.org", "Password123", Role.AUTHORITY);
        String authorityToken = loginAndExtractToken("authority@relief.org", "Password123");

        // AUTHORITY provisions operational staff via /api/auth/users -> 201 Created
        mockMvc.perform(post("/api/auth/users")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Staff Coord","email":"staffcoord@relief.org","password":"Password123","role":"COORDINATOR"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("COORDINATOR"))
                .andExpect(jsonPath("$.email").value("staffcoord@relief.org"));

        // Register CITIZEN users via public /api/auth/register (explicit CITIZEN & omitted role default)
        String citizenToken = registerCitizenAndExtractToken(
                "Ramesh Citizen", "citizen@relief.org", "Password123", true
        );
        String otherCitizenToken = registerCitizenAndExtractToken(
                "Other Citizen", "citizen-other@relief.org", "Password123", false
        );

        // CITIZEN cannot provision staff via /api/auth/users -> 403 Forbidden
        mockMvc.perform(post("/api/auth/users")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Blocked Staff","email":"blocked@relief.org","password":"Password123","role":"RESCUE_LEAD"}
                                """))
                .andExpect(status().isForbidden());

        // Duplicate citizen registration should return 409 Conflict
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Dup","email":"citizen@relief.org","password":"Password123","role":"CITIZEN"}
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
        long predictionId = predictionJson.path("predictionId").asLong();
        assertThat(predictionJson.path("cycloneProbabilityPercent").asInt()).isGreaterThanOrEqualTo(75);

        // Single forecast GET /{id} endpoint
        mockMvc.perform(get("/api/ai/cyclone-prediction/" + predictionId)
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.predictionId").value(predictionId))
                .andExpect(jsonPath("$.region").value("East Coast - Bay of Bengal"))
                .andExpect(jsonPath("$.earlyWarningTriggered").value(true));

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
                .andExpect(jsonPath("$.aiProviderUsed").value("HEURISTIC_METEOROLOGICAL_ENGINE"))
                .andExpect(jsonPath("$.answer").value(containsString("East Coast - Bay of Bengal")));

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

        // /api/distress-requests/my returns caller's own requests and excludes other citizens' requests
        mockMvc.perform(get("/api/distress-requests/my")
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(distressId));

        mockMvc.perform(get("/api/distress-requests/my")
                        .header("Authorization", "Bearer " + otherCitizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(0)));

        // IDOR check: another CITIZEN cannot read someone else's distress request -> 403 Forbidden
        mockMvc.perform(get("/api/distress-requests/" + distressId)
                        .header("Authorization", "Bearer " + otherCitizenToken))
                .andExpect(status().isForbidden());

        // Owner CITIZEN can read their own distress request -> 200 OK
        mockMvc.perform(get("/api/distress-requests/" + distressId)
                        .header("Authorization", "Bearer " + citizenToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(distressId));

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

    private void bootstrapUserIfAbsent(String name, String email, String rawPassword, Role role) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        user.setRole(role);
        userRepository.save(user);
    }

    private String loginAndExtractToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return jsonMapper.readTree(result.getResponse().getContentAsString())
                .path("token")
                .asString();
    }

    private String registerCitizenAndExtractToken(String name, String email, String password, boolean explicitRole) throws Exception {
        String body = explicitRole
                ? """
                  {"name":"%s","email":"%s","password":"%s","role":"CITIZEN"}
                  """.formatted(name, email, password)
                : """
                  {"name":"%s","email":"%s","password":"%s"}
                  """.formatted(name, email, password);

        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("CITIZEN"))
                .andReturn();

        return jsonMapper.readTree(result.getResponse().getContentAsString())
                .path("token")
                .asString();
    }
}
