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

    @Test
    void rescueDispatchResourceAllocationShelterCapacityAndAnalyticsWorkflow() throws Exception {
        String authorityToken = registerAndGetToken("Auth Lead", "auth2@relief.org", "AUTHORITY");
        String rescueToken = registerAndGetToken("Rescue Lead", "rescue2@relief.org", "RESCUE_LEAD");
        String resourceToken = registerAndGetToken("Resource Mgr", "resource2@relief.org", "RESOURCE_MANAGER");
        String coordinatorToken = registerAndGetToken("Camp Coord", "coord2@relief.org", "COORDINATOR");
        String citizenToken = registerAndGetToken("Citizen Caller", "citizen2@relief.org", "CITIZEN");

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

        mockMvc.perform(get("/api/rescue/teams")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].status").value("AVAILABLE"));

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
                .andReturn());

        // Second check-in hits 100% capacity -> shelter becomes FULL
        mockMvc.perform(post("/api/shelters/" + shelterId + "/evacuees")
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
                .andExpect(status().isCreated());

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
                .andExpect(jsonPath("$.treatmentStatus").value("STABILIZED"));

        // 4. Relief resources: create, atomic allocate (triggers <20% low-stock alert), reject over-allocation, restock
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

        // 5. Analytics summary endpoint & AI insights reading live shelter/resource state
        mockMvc.perform(get("/api/analytics/summary")
                        .header("Authorization", "Bearer " + authorityToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.completedMissions").value(1))
                .andExpect(jsonPath("$.totalShelters").value(1))
                .andExpect(jsonPath("$.totalEvacuees").value(2))
                .andExpect(jsonPath("$.overallShelterOccupancyPercent").value(100.0));

        mockMvc.perform(post("/api/ai/cyclone-prediction/insights")
                        .header("Authorization", "Bearer " + authorityToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question": "Are current shelter capacities sufficient?"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answer").value(containsString("shelter")));
    }

    private String registerAndGetToken(String name, String email, String role) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"%s","email":"%s","password":"Password123","role":"%s"}
                                """.formatted(name, email, role)))
                .andExpect(status().isCreated())
                .andReturn();
        return jsonMapper.readTree(result.getResponse().getContentAsString()).path("token").asString();
    }

    private long extractId(MvcResult result) throws Exception {
        JsonNode root = jsonMapper.readTree(result.getResponse().getContentAsString());
        return root.path("id").asLong();
    }
}
