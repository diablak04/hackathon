package com.smarthub.backend.tasks;

import com.smarthub.backend.household.HouseholdService;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TaskService {

    public record TasksUpdatedEvent(List<TaskDto> tasks) {
    }

    private final TaskRepository taskRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final HouseholdService household;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedInitialTasksIfEmpty() {
        if (taskRepository.count() > 0) {
            return;
        }
        createInternal("Odebrać paczkę z paczkomatu", "Michał", "Do 18:00", null);
        createInternal("Kupić mleko i kawę ziarnistą", "Ania", "Popołudnie", null);
        createInternal("Podlać rośliny w salonie", "Wszyscy", "Wieczór", null);
    }

    /** Zadania danej osoby + wspolne ("Wszyscy"). */
    public List<TaskDto> tasksFor(UUID memberId, String memberName) {
        return getAllTasks().stream().filter(t -> t.ownerId() != null
                ? t.ownerId().equals(memberId.toString())
                : t.owner().equalsIgnoreCase("Wszyscy") || t.owner().equalsIgnoreCase(memberName)).toList();
    }

    public List<TaskDto> getAllTasks() {
        return taskRepository.findAllByOrderByCompletedAscCreatedAtDesc()
                .stream()
                .map(TaskDto::from)
                .toList();
    }

    @Transactional
    public TaskDto addTask(String title, String owner, String timeLabel) {
        return addTask(title, owner, timeLabel, null);
    }

    /** dueDate == null: z opisu ("jutro", "pojutrze"), inaczej dzis. */
    public TaskDto addTask(String title, String owner, String timeLabel, LocalDate dueDate) {
        HubTask saved = createInternal(
                title,
                (owner == null || owner.isBlank()) ? "Wszyscy" : owner,
                (timeLabel == null || timeLabel.isBlank()) ? "Dziś" : timeLabel,
                dueDate
        );
        broadcast();
        return TaskDto.from(saved);
    }

    @Transactional
    public Optional<TaskDto> toggleTask(String id) {
        UUID uuid;
        try {
            uuid = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        Optional<HubTask> found = taskRepository.findById(uuid);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        HubTask task = found.get();
        task.setCompleted(!task.isCompleted());
        HubTask saved = taskRepository.save(task);
        broadcast();
        return Optional.of(TaskDto.from(saved));
    }

    @Transactional
    public Optional<TaskDto> completeByQuery(String query) {
        if (query == null || query.isBlank()) return Optional.empty();
        String q = query.toLowerCase();
        Optional<HubTask> match = taskRepository.findAllByOrderByCompletedAscCreatedAtDesc().stream()
                .filter(t -> !t.isCompleted() && t.getTitle().toLowerCase().contains(q))
                .findFirst();
        if (match.isEmpty()) return Optional.empty();
        HubTask task = match.get();
        task.setCompleted(true);
        HubTask saved = taskRepository.save(task);
        broadcast();
        return Optional.of(TaskDto.from(saved));
    }

    @Transactional
    public boolean deleteTask(String id) {
        UUID uuid;
        try {
            uuid = UUID.fromString(id);
        } catch (IllegalArgumentException e) {
            return false;
        }
        if (!taskRepository.existsById(uuid)) {
            return false;
        }
        taskRepository.deleteById(uuid);
        broadcast();
        return true;
    }

    @Transactional
    public List<TaskDto> clearCompleted() {
        List<HubTask> done = taskRepository.findAllByOrderByCompletedAscCreatedAtDesc().stream()
                .filter(HubTask::isCompleted)
                .toList();
        taskRepository.deleteAll(done);
        broadcast();
        return getAllTasks();
    }

    private HubTask createInternal(String title, String owner, String timeLabel, LocalDate dueDate) {
        HubTask t = new HubTask();
        t.setId(UUID.randomUUID());
        t.setTitle(title.trim());
        t.setOwner(owner.trim());
        // "dla Zosi" -> id Zosi z bazy domownikow (gdy jest); "Wszyscy" i imiona spoza bazy -> null
        t.setOwnerId(owner.trim().equalsIgnoreCase("Wszyscy") ? null : household.findMemberIdByName(owner).orElse(null));
        t.setTimeLabel(timeLabel.trim());
        String label = timeLabel.toLowerCase(java.util.Locale.ROOT);
        LocalDate today = LocalDate.now();
        t.setDueDate(dueDate != null ? dueDate
                : label.contains("pojutrze") ? today.plusDays(2)
                : label.contains("jutro") ? today.plusDays(1)
                : today);
        t.setCompleted(false);
        t.setCreatedAt(OffsetDateTime.now());
        return taskRepository.save(t);
    }

    private void broadcast() {
        eventPublisher.publishEvent(new TasksUpdatedEvent(getAllTasks()));
    }
}
