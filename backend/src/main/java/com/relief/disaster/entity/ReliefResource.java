package com.relief.disaster.entity;

import com.relief.disaster.entity.enums.ResourceCategory;
import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "relief_resources")
public class ReliefResource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 150)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ResourceCategory category;

    @Column(nullable = false, length = 40)
    private String unit;

    @Column(nullable = false, length = 150)
    private String warehouseLocation;

    @Column(nullable = false)
    private int initialStock;

    @Column(nullable = false)
    private int availableStock;

    @Column(nullable = false)
    private boolean lowStockAlertSent = false;

    @Column(nullable = false)
    private Instant updatedAt;

    @PrePersist
    @PreUpdate
    void onSave() {
        this.updatedAt = Instant.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public ResourceCategory getCategory() { return category; }
    public void setCategory(ResourceCategory category) { this.category = category; }

    public String getUnit() { return unit; }
    public void setUnit(String unit) { this.unit = unit; }

    public String getWarehouseLocation() { return warehouseLocation; }
    public void setWarehouseLocation(String warehouseLocation) { this.warehouseLocation = warehouseLocation; }

    public int getInitialStock() { return initialStock; }
    public void setInitialStock(int initialStock) { this.initialStock = initialStock; }

    public int getAvailableStock() { return availableStock; }
    public void setAvailableStock(int availableStock) { this.availableStock = availableStock; }

    public boolean isLowStockAlertSent() { return lowStockAlertSent; }
    public void setLowStockAlertSent(boolean lowStockAlertSent) { this.lowStockAlertSent = lowStockAlertSent; }

    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
