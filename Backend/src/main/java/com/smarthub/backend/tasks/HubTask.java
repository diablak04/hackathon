package com.smarthub.backend.tasks;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "hub_tasks")
@Getter
@Setter
@NoArgsConstructor
public class HubTask {

    @Id
    private UUID id;

    @Column(nullable = false, length = 255)
    private String title;

    @Column(name = "due_date", nullable = false)
    private LocalDate dueDate;

    @Column(nullable = false)
    private boolean completed;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false, length = 60)
    private String owner;

    @Column(name = "time_label", nullable = false, length = 60)
    private String timeLabel;

    /** Domownik, do ktorego nalezy zadanie (V3: hub_tasks.owner_id); null = "Wszyscy" albo imie spoza bazy. */
    @Column(name = "owner_id")
    private UUID ownerId;
}
