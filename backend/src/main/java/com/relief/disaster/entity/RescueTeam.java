package com.relief.disaster.entity;

import com.relief.disaster.entity.enums.RescueTeamStatus;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "rescue_teams")
public class RescueTeam {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 120)
    private String name;

    @Column(nullable = false, length = 120)
    private String specialization;

    @Column(nullable = false, length = 150)
    private String baseZone;

    @Column(nullable = false)
    private int memberCount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "lead_user_id")
    private User teamLead;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private RescueTeamStatus status = RescueTeamStatus.AVAILABLE;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @PrePersist
    void onCreate() {
        this.createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getSpecialization() { return specialization; }
    public void setSpecialization(String specialization) { this.specialization = specialization; }

    public String getBaseZone() { return baseZone; }
    public void setBaseZone(String baseZone) { this.baseZone = baseZone; }

    public int getMemberCount() { return memberCount; }
    public void setMemberCount(int memberCount) { this.memberCount = memberCount; }

    public User getTeamLead() { return teamLead; }
    public void setTeamLead(User teamLead) { this.teamLead = teamLead; }

    public RescueTeamStatus getStatus() { return status; }
    public void setStatus(RescueTeamStatus status) { this.status = status; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
