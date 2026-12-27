package com.relief.disaster.entity;

import com.relief.disaster.entity.enums.TreatmentStatus;
import com.relief.disaster.entity.enums.UrgencyLevel;
import jakarta.persistence.*;
import org.hibernate.annotations.ColumnDefault;
import java.time.Instant;

@Entity
@Table(name = "evacuees")
public class Evacuee {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "shelter_id", nullable = false)
    private Shelter shelter;

    @Column(nullable = false, length = 150)
    private String fullName;

    @Column(nullable = false)
    private int age;

    @Column(length = 120)
    private String familyGroup;

    @Column(length = 500)
    private String medicalNeed;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private UrgencyLevel urgency;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TreatmentStatus treatmentStatus = TreatmentStatus.WAITING;

    @Column(length = 500)
    private String assignedMedicalNote;

    @Column(nullable = false)
    @ColumnDefault("false")
    private boolean checkedOut = false;

    @Column(nullable = false, updatable = false)
    private Instant checkedInAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        this.checkedInAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Shelter getShelter() { return shelter; }
    public void setShelter(Shelter shelter) { this.shelter = shelter; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public int getAge() { return age; }
    public void setAge(int age) { this.age = age; }

    public String getFamilyGroup() { return familyGroup; }
    public void setFamilyGroup(String familyGroup) { this.familyGroup = familyGroup; }

    public String getMedicalNeed() { return medicalNeed; }
    public void setMedicalNeed(String medicalNeed) { this.medicalNeed = medicalNeed; }

    public UrgencyLevel getUrgency() { return urgency; }
    public void setUrgency(UrgencyLevel urgency) { this.urgency = urgency; }

    public TreatmentStatus getTreatmentStatus() { return treatmentStatus; }
    public void setTreatmentStatus(TreatmentStatus treatmentStatus) { this.treatmentStatus = treatmentStatus; }

    public String getAssignedMedicalNote() { return assignedMedicalNote; }
    public void setAssignedMedicalNote(String assignedMedicalNote) { this.assignedMedicalNote = assignedMedicalNote; }

    public boolean isCheckedOut() { return checkedOut; }
    public void setCheckedOut(boolean checkedOut) { this.checkedOut = checkedOut; }

    public Instant getCheckedInAt() { return checkedInAt; }
    public void setCheckedInAt(Instant checkedInAt) { this.checkedInAt = checkedInAt; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
