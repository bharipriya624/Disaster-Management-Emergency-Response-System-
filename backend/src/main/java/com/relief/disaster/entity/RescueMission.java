package com.relief.disaster.entity;

import com.relief.disaster.entity.enums.MissionStatus;
import com.relief.disaster.entity.enums.UrgencyLevel;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "rescue_missions")
public class RescueMission {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "distress_request_id", nullable = false)
    private DistressRequest distressRequest;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "rescue_team_id", nullable = false)
    private RescueTeam rescueTeam;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UrgencyLevel priority;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MissionStatus status = MissionStatus.ASSIGNED;

    @Column(nullable = false)
    private int rescuedCount = 0;

    @Column(length = 1500)
    private String fieldNotes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "dispatched_by_id")
    private User dispatchedBy;

    @Column(nullable = false, updatable = false)
    private Instant assignedAt;

    @Column(nullable = false)
    private Instant updatedAt;

    private Instant completedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.assignedAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public DistressRequest getDistressRequest() { return distressRequest; }
    public void setDistressRequest(DistressRequest distressRequest) { this.distressRequest = distressRequest; }

    public RescueTeam getRescueTeam() { return rescueTeam; }
    public void setRescueTeam(RescueTeam rescueTeam) { this.rescueTeam = rescueTeam; }

    public UrgencyLevel getPriority() { return priority; }
    public void setPriority(UrgencyLevel priority) { this.priority = priority; }

    public MissionStatus getStatus() { return status; }
    public void setStatus(MissionStatus status) { this.status = status; }

    public int getRescuedCount() { return rescuedCount; }
    public void setRescuedCount(int rescuedCount) { this.rescuedCount = rescuedCount; }

    public String getFieldNotes() { return fieldNotes; }
    public void setFieldNotes(String fieldNotes) { this.fieldNotes = fieldNotes; }

    public User getDispatchedBy() { return dispatchedBy; }
    public void setDispatchedBy(User dispatchedBy) { this.dispatchedBy = dispatchedBy; }

    public Instant getAssignedAt() { return assignedAt; }
    public void setAssignedAt(Instant assignedAt) { this.assignedAt = assignedAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }

    public Instant getCompletedAt() { return completedAt; }
    public void setCompletedAt(Instant completedAt) { this.completedAt = completedAt; }
}
