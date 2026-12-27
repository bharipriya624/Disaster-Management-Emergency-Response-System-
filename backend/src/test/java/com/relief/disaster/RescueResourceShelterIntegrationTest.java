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

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class RescueResourceShelterIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void rescueDispatchResourceAllocationShelterCapacityAndAnalyticsWorkflow() throws Exception {
        // Public register with AUTHORITY is rejected -> 403
        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Blocked Auth","email":"blocked-auth2@relief.org","password":"Password123","role":"AUTHORITY"}
                                """))
                .andExpect(status().isForbidden());

        // Bootstrap AUTHORITY via repository + PasswordEncoder and provision staff via POST /api/auth/users
        bootstrapUserIfAbsent("Auth Lead", "auth2@relief.org", "Password123", Role.AUTHORITY);
        String authorityToken = loginAndGetToken("auth2@relief.org", "Password123");

        String rescueToken = provisionStaffAndGetToken(authorityToken, "Rescue Lead", "rescue2@relief.org", Role.RESCUE_LEAD);
        String resourceToken = provisionStaffAndGetToken(authorityToken, "Resource Mgr", "resource2@relief.org", Role.RESOURCE_MANAGER);
        String coordinatorToken = provisionStaffAndGetToken(authorityToken, "Camp Coord", "coord2@relief.org", Role.COORDINATOR);
        String citizenToken = registerCitizenAndGetToken("Citizen Caller", "citizen2@relief.org");

        // 1. Register rescue team & citizen distress request
        long teamId = extractId(mockMvc.perform(post("/api/rescue/teams")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Coastal Unit 1",
                                  "specialization": "Flood Rescue",
                                  "baseZone": "North Sector",
                                  "memberCount": 8
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("AVAILABLE"))
                .andReturn());

        // GET /api/rescue/teams/{id}
        mockMvc.perform(get("/api/rescue/teams/" + teamId)
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(teamId))
                .andExpect(jsonPath("$.name").value("Coastal Unit 1"))
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        long distressId = extractId(mockMvc.perform(post("/api/distress-requests")
                        .header("Authorization", "Bearer " + citizenToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "callerName": "Suresh",
                                  "contactPhone": "9998887776",
                                  "location": "North Sector Bridge",
                                  "description": "Stranded family on rooftop",
                                  "urgency": "HIGH"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn());

        // 2. Dispatch rescue team -> team becomes DEPLOYED
        long missionId = extractId(mockMvc.perform(post("/api/rescue/dispatch")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"requestId": %d, "teamId": %d, "priority": "HIGH"}
                                """.formatted(distressId, teamId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ASSIGNED"))
                .andReturn());

        // GET /api/rescue/missions/{id}
        mockMvc.perform(get("/api/rescue/missions/" + missionId)
                        .header("Authorization", "Bearer " + rescueToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(missionId))
                .andExpect(jsonPath("$.status").value("ASSIGNED"));

        // Attempting to dispatch already DEPLOYED team -> 400 Bad Request
        mockMvc.perform(post("/api/rescue/dispatch")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"requestId": %d, "teamId": %d, "priority": "HIGH"}
                                """.formatted(distressId, teamId)))
                .andExpect(status().isBadRequest());

        // Progress mission: EN_ROUTE -> IN_PROGRESS -> COMPLETED (frees team back to AVAILABLE)
        mockMvc.perform(patch("/api/rescue/missions/" + missionId + "/status")
                        .header("Authorization", "Bearer " + rescueToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "EN_ROUTE", "fieldNotes": "Departed base"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("EN_ROUTE"));

        mockMvc.perform(patch("/api/rescue/missions/" + missionId + "/status")
                        .header("Authorization", "Bearer " + rescueToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "COMPLETED", "rescuedCount": 4, "fieldNotes": "All 4 safely evacuated"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.rescuedCount").value(4));

        mockMvc.perform(get("/api/rescue/missions/" + missionId)
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.rescuedCount").value(4));

        mockMvc.perform(get("/api/rescue/teams/" + teamId)
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("AVAILABLE"));

        // 3. Create shelter (capacity = 2) & test 85% / 100% capacity rules + evacuee triage
        long shelterId = extractId(mockMvc.perform(post("/api/shelters")
                        .header("Authorization", "Bearer " + coordinatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Central High School Relief Camp",
                                  "location": "North Sector",
                                  "maxCapacity": 2,
                                  "contactPerson": "Dr. Mehta"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.availableSpots").value(2))
                .andReturn());

        long evacueeId = extractId(mockMvc.perform(post("/api/shelters/" + shelterId + "/evacuees")
                        .header("Authorization", "Bearer " + coordinatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Ramesh Kumar",
                                  "age": 42,
                                  "familyGroup": "Kumar Family",
                                  "medicalNeed": "Asthma inhaler required",
                                  "urgency": "HIGH"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.treatmentStatus").value("WAITING"))
                .andExpect(jsonPath("$.checkedOut").value(false))
                .andReturn());

        // GET /api/shelters/evacuees/{evacueeId}
        mockMvc.perform(get("/api/shelters/evacuees/" + evacueeId)
                        .header("Authorization", "Bearer " + coordinatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(evacueeId))
                .andExpect(jsonPath("$.fullName").value("Ramesh Kumar"))
                .andExpect(jsonPath("$.checkedOut").value(false));

        // Second check-in hits 100% capacity -> shelter becomes FULL
        long secondEvacueeId = extractId(mockMvc.perform(post("/api/shelters/" + shelterId + "/evacuees")
                        .header("Authorization", "Bearer " + coordinatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Anita Kumar",
                                  "age": 38,
                                  "familyGroup": "Kumar Family",
                                  "medicalNeed": "None",
                                  "urgency": "LOW"
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn());

        // Third check-in must be blocked (100% occupancy rule) -> 400 Bad Request
        mockMvc.perform(post("/api/shelters/" + shelterId + "/evacuees")
                        .header("Authorization", "Bearer " + coordinatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Overflow Person",
                                  "age": 29,
                                  "urgency": "MEDIUM"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("100% capacity")));

        // Update medical triage status
        mockMvc.perform(patch("/api/shelters/evacuees/" + evacueeId + "/treatment")
                        .header("Authorization", "Bearer " + coordinatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"treatmentStatus": "STABILIZED", "assignedMedicalNote": "Inhaler provided"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.treatmentStatus").value("STABILIZED"))
                .andExpect(jsonPath("$.checkedOut").value(false));

        // 4. Relief resources: create, GET /{id}, atomic allocate (triggers <20% low-stock alert), reject over-allocation, restock
        long resourceId = extractId(mockMvc.perform(post("/api/resources")
                        .header("Authorization", "Bearer " + resourceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Emergency Medical Kits",
                                  "category": "MEDICINE",
                                  "unit": "kits",
                                  "warehouseLocation": "Central Warehouse",
                                  "initialStock": 100
                                }
                                """))
                .andExpect(status().isCreated())
                .andReturn());

        // GET /api/resources/{id}
        mockMvc.perform(get("/api/resources/" + resourceId)
                        .header("Authorization", "Bearer " + resourceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(resourceId))
                .andExpect(jsonPath("$.availableStock").value(100))
                .andExpect(jsonPath("$.lowStock").value(false));

        // Allocate 85 -> remaining 15 (< 20%) triggers lowStockAlertSent
        mockMvc.perform(post("/api/resources/allocate")
                        .header("Authorization", "Bearer " + resourceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "resourceId": %d,
                                  "shelterId": %d,
                                  "quantity": 85,
                                  "prePositioned": true,
                                  "notes": "Pre-cyclone staging"
                                }
                                """.formatted(resourceId, shelterId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantity").value(85));

        mockMvc.perform(get("/api/resources?lowStockOnly=true")
                        .header("Authorization", "Bearer " + resourceToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].lowStock").value(true))
                .andExpect(jsonPath("$[0].lowStockAlertSent").value(true));

        // Over-allocation (20 > 15 remaining) -> 400 Bad Request
        mockMvc.perform(post("/api/resources/allocate")
                        .header("Authorization", "Bearer " + resourceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"resourceId": %d, "shelterId": %d, "quantity": 20}
                                """.formatted(resourceId, shelterId)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Insufficient stock")));

        // Restock +50 -> back above 20%
        mockMvc.perform(patch("/api/resources/" + resourceId + "/restock")
                        .header("Authorization", "Bearer " + resourceToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"quantity": 50}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.availableStock").value(65))
                .andExpect(jsonPath("$.lowStockAlertSent").value(false));

        // 5. Analytics summary endpoint & AI insights at 100% shelter occupancy
        mockMvc.perform(get("/api/analytics/summary")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedMissions").value(1))
                .andExpect(jsonPath("$.totalShelters").value(1))
                .andExpect(jsonPath("$.totalEvacuees").value(2))
                .andExpect(jsonPath("$.overallShelterOccupancyPercent").value(100.0))
                .andExpect(jsonPath("$.urgentMedicalEvacuees").value(1));

        mockMvc.perform(post("/api/ai/cyclone-prediction/insights")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question": "Are current shelter capacities sufficient?"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value(containsString("shelter")));

        // 6. Evacuee explicit checkout & DISCHARGED auto-checkout decrement occupancy and reopen FULL shelter
        mockMvc.perform(post("/api/shelters/evacuees/" + evacueeId + "/checkout")
                        .header("Authorization", "Bearer " + coordinatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.checkedOut").value(true));

        // Duplicate checkout is rejected
        mockMvc.perform(post("/api/shelters/evacuees/" + evacueeId + "/checkout")
                        .header("Authorization", "Bearer " + coordinatorToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("already checked out")));

        mockMvc.perform(get("/api/shelters/" + shelterId)
                        .header("Authorization", "Bearer " + coordinatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentOccupancy").value(1))
                .andExpect(jsonPath("$.availableSpots").value(1))
                .andExpect(jsonPath("$.occupancyPercent").value(50.0))
                .andExpect(jsonPath("$.status").value("OPEN"));

        // Treatment DISCHARGED automatically checks out the remaining evacuee and decrements occupancy to 0
        mockMvc.perform(patch("/api/shelters/evacuees/" + secondEvacueeId + "/treatment")
                        .header("Authorization", "Bearer " + coordinatorToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"treatmentStatus": "DISCHARGED", "assignedMedicalNote": "Cleared to return home"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.treatmentStatus").value("DISCHARGED"))
                .andExpect(jsonPath("$.checkedOut").value(true));

        mockMvc.perform(get("/api/shelters/" + shelterId)
                        .header("Authorization", "Bearer " + coordinatorToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.currentOccupancy").value(0))
                .andExpect(jsonPath("$.availableSpots").value(2))
                .andExpect(jsonPath("$.occupancyPercent").value(0.0))
                .andExpect(jsonPath("$.status").value("OPEN"));

        mockMvc.perform(get("/api/analytics/summary")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalShelterOccupancy").value(0))
                .andExpect(jsonPath("$.overallShelterOccupancyPercent").value(0.0))
                .andExpect(jsonPath("$.urgentMedicalEvacuees").value(0));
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

    private String provisionStaffAndGetToken(String authorityToken, String name, String email, Role role) throws Exception {
        mockMvc.perform(post("/api/auth/users")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","email":"%s","password":"Password123","role":"%s"}
                                """.formatted(name, email, role.name())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value(role.name()));
        return loginAndGetToken(email, "Password123");
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"%s","password":"%s"}
                                """.formatted(email, password)))
                .andExpect(status().isOk())
                .andReturn();
        return jsonMapper.readTree(result.getResponse().getContentAsString()).path("token").asString();
    }

    private String registerCitizenAndGetToken(String name, String email) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","email":"%s","password":"Password123","role":"CITIZEN"}
                                """.formatted(name, email)))
                .andExpect(status().isCreated())
                .andReturn();
        return jsonMapper.readTree(result.getResponse().getContentAsString()).path("token").asString();
    }

    private long extractId(MvcResult result) throws Exception {
        JsonNode root = jsonMapper.readTree(result.getResponse().getContentAsString());
        return root.path("id").asLong();
    }
}
