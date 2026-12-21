package com.relief.disaster.config;

import com.relief.disaster.entity.ReliefResource;
import com.relief.disaster.entity.RescueTeam;
import com.relief.disaster.entity.Shelter;
import com.relief.disaster.entity.User;
import com.relief.disaster.entity.enums.RescueTeamStatus;
import com.relief.disaster.entity.enums.ResourceCategory;
import com.relief.disaster.entity.enums.Role;
import com.relief.disaster.entity.enums.ShelterStatus;
import com.relief.disaster.repository.ReliefResourceRepository;
import com.relief.disaster.repository.RescueTeamRepository;
import com.relief.disaster.repository.ShelterRepository;
import com.relief.disaster.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true")
public class DemoDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final UserRepository userRepository;
    private final RescueTeamRepository rescueTeamRepository;
    private final ReliefResourceRepository resourceRepository;
    private final ShelterRepository shelterRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(
            UserRepository userRepository,
            RescueTeamRepository rescueTeamRepository,
            ReliefResourceRepository resourceRepository,
            ShelterRepository shelterRepository,
            PasswordEncoder passwordEncoder
    ) {
        this.userRepository = userRepository;
        this.rescueTeamRepository = rescueTeamRepository;
        this.resourceRepository = resourceRepository;
        this.shelterRepository = shelterRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        if (userRepository.count() > 0) {
            return;
        }

        User authority = createUser("Haripriya B", "authority@relief.org", Role.AUTHORITY);
        User rescueLead = createUser("Arjun Menon", "rescue@relief.org", Role.RESCUE_LEAD);
        createUser("Kavya Rao", "resource@relief.org", Role.RESOURCE_MANAGER);
        createUser("Dr. Mehta", "coordinator@relief.org", Role.COORDINATOR);
        createUser("Ramesh Citizen", "citizen@relief.org", Role.CITIZEN);

        RescueTeam coastal = new RescueTeam();
        coastal.setName("Coastal Alpha Swift Rescue");
        coastal.setSpecialization("Marine & Flood Evacuation");
        coastal.setBaseZone("East Coast - Bay of Bengal");
        coastal.setMemberCount(12);
        coastal.setTeamLead(rescueLead);
        coastal.setStatus(RescueTeamStatus.AVAILABLE);

        RescueTeam urban = new RescueTeam();
        urban.setName("Metro Rapid Response Bravo");
        urban.setSpecialization("Urban Search & Medical Extraction");
        urban.setBaseZone("Ward 14 - East Zone");
        urban.setMemberCount(10);
        urban.setTeamLead(rescueLead);
        urban.setStatus(RescueTeamStatus.AVAILABLE);
        rescueTeamRepository.saveAll(List.of(coastal, urban));

        ReliefResource food = resource("Ready-to-Eat Meal Kits", ResourceCategory.FOOD, "packets", "Central Warehouse A", 1200);
        ReliefResource water = resource("Purified Drinking Water", ResourceCategory.WATER, "liters", "Central Warehouse A", 2500);
        ReliefResource medicine = resource("Emergency Trauma & Asthma Kits", ResourceCategory.MEDICINE, "kits", "Medical Depot B", 400);
        ReliefResource shelterKits = resource("Weatherproof Tarpaulin & Bedding Kits", ResourceCategory.SHELTER_KITS, "kits", "Coastal Staging Hub", 500);
        ReliefResource boats = resource("Inflatable Rescue Boats", ResourceCategory.RESCUE_EQUIPMENT, "units", "Harbor Sector 3", 20);
        resourceRepository.saveAll(List.of(food, water, medicine, shelterKits, boats));

        Shelter s1 = shelter("Central High School Relief Camp", "North Sector", 300, "Dr. Mehta", ShelterStatus.OPEN);
        Shelter s2 = shelter("East Coast Cyclone Shelter 1", "Ward 14 - East Coast", 450, "Coordinator Priya", ShelterStatus.PRE_OPENED);
        Shelter s3 = shelter("Harbor Community Auditorium", "Harbor Sector 3", 200, "Dr. Nair", ShelterStatus.OPEN);
        shelterRepository.saveAll(List.of(s1, s2, s3));

        log.info("Seeded default users (password: Password123), rescue teams, relief resources, and shelters (authority={}).",
                authority.getEmail());
    }

    private User createUser(String name, String email, Role role) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode("Password123"));
        user.setRole(role);
        return userRepository.save(user);
    }

    private ReliefResource resource(String name, ResourceCategory category, String unit, String warehouse, int stock) {
        ReliefResource r = new ReliefResource();
        r.setName(name);
        r.setCategory(category);
        r.setUnit(unit);
        r.setWarehouseLocation(warehouse);
        r.setInitialStock(stock);
        r.setAvailableStock(stock);
        return r;
    }

    private Shelter shelter(String name, String location, int maxCapacity, String contact, ShelterStatus status) {
        Shelter s = new Shelter();
        s.setName(name);
        s.setLocation(location);
        s.setMaxCapacity(maxCapacity);
        s.setCurrentOccupancy(0);
        s.setContactPerson(contact);
        s.setStatus(status);
        return s;
    }
}
