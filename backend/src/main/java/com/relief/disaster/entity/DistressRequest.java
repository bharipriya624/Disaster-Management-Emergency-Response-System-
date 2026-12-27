package com.relief.disaster.entity;

import com.relief.disaster.entity.enums.DistressStatus;
import com.relief.disaster.entity.enums.UrgencyLevel;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import java.time.Instant;

@Entity
@Table(name = "distress_requests")
public class DistressRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "disaster_incident_id")
    private DisasterIncident disasterIncident;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reporter_id")
    private User reporter;

    @Column(nullable = false, length = 120)
    private String callerName;

    @Column(length = 40)
    private String contactPhone;

    @Column(nullable = false, length = 180)
    private String location;

    @Column(nullable = false, length = 1500)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UrgencyLevel urgency;

    @Column(nullable = false)
    private boolean flaggedImmediate = false;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DistressStatus status = DistressStatus.PENDING;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    @Column(nullable = false)
    @ColumnDefault("CURRENT_TIMESTAMP")
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public DisasterIncident getDisasterIncident() { return disasterIncident; }
    public void setDisasterIncident(DisasterIncident disasterIncident) { this.disasterIncident = disasterIncident; }

    public User getReporter() { return reporter; }
    public void setReporter(User reporter) { this.reporter = reporter; }

    public String getCallerName() { return callerName; }
    public void setCallerName(String callerName) { this.callerName = callerName; }

    public String getContactPhone() { return contactPhone; }
    public void setContactPhone(String contactPhone) { this.contactPhone = contactPhone; }

    public String getLocation() { return location; }
    public void setLocation(String location) { this.location = location; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public UrgencyLevel getUrgency() { return urgency; }
    public void setUrgency(UrgencyLevel urgency) { this.urgency = urgency; }

    public boolean isFlaggedImmediate() { return flaggedImmediate; }
    public void setFlaggedImmediate(boolean flaggedImmediate) { this.flaggedImmediate = flaggedImmediate; }

    public DistressStatus getStatus() { return status; }
    public void setStatus(DistressStatus status) { this.status = status; }

    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
