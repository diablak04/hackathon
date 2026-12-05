package com.smarthub.backend.tasks;

import com.smarthub.backend.household.HubGuard;
import com.smarthub.backend.household.Permission;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/tasks")
@RequiredArgsConstructor
public class TaskController {

    private final TaskService taskService;
    private final HubGuard guard;

    /**
     * Swoje zadania (albo "Wszyscy") = OWN_TASKS; cudze = ASSIGN_TASKS (rodzic).
     * Wlasnosc po owner_id, a dla zadan bez id (imie spoza bazy) - po imieniu.
     */
    private void requireFor(String token, String ownerName, String ownerId) {
        var s = guard.session(token);
        String me = guard.primaryName(token);
        boolean own = ownerId != null
                ? s.isPresent() && ownerId.equals(String.valueOf(s.get().primary()))
                : ownerName == null || ownerName.isBlank() || ownerName.equalsIgnoreCase("Wszyscy")
                  || (me != null && ownerName.equalsIgnoreCase(me));
        guard.require(token, own ? Permission.OWN_TASKS : Permission.ASSIGN_TASKS);
    }

    private void requireForTask(String token, String id) {
        taskService.getAllTasks().stream().filter(t -> t.id().equals(id)).findFirst()
                .ifPresentOrElse(t -> requireFor(token, t.owner(), t.ownerId()), () -> guard.require(token, Permission.OWN_TASKS));
    }

    /** Zadania osoby z biletu + wspolne. */
    @GetMapping("/mine")
    public List<TaskDto> myTasks(@RequestHeader(value = HubGuard.HEADER, required = false) String token) {
        var s = guard.session(token).orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.UNAUTHORIZED, "Hub jest zablokowany – najpierw spójrz w kamerę."));
        return taskService.tasksFor(s.primary(), guard.primaryName(token));
    }

    /** dueDate: yyyy-MM-dd (opcjonalnie; domyslnie z "time" - "jutro" itd. - albo dzis). */
    public record CreateTaskRequest(String title, String owner, String time, String dueDate) {
    }

    @GetMapping
    public List<TaskDto> listTasks() {
        return taskService.getAllTasks();
    }

    @PostMapping
    public ResponseEntity<TaskDto> createTask(@RequestHeader(value = HubGuard.HEADER, required = false) String token, @RequestBody CreateTaskRequest body) {
        if (body == null || body.title() == null || body.title().isBlank()) {
            return ResponseEntity.badRequest().build();
        }
        String ownerId = body.owner() == null || body.owner().isBlank() ? null
                : guard.memberIdByName(body.owner()).map(String::valueOf).orElse(null);
        requireFor(token, body.owner(), ownerId);
        String owner = body.owner() == null || body.owner().isBlank() ? guard.primaryName(token) : body.owner();
        java.time.LocalDate due;
        try {
            due = body.dueDate() == null || body.dueDate().isBlank() ? null : java.time.LocalDate.parse(body.dueDate());
        } catch (java.time.format.DateTimeParseException e) {
            return ResponseEntity.badRequest().build();
        }
        return ResponseEntity.ok(taskService.addTask(body.title(), owner, body.time(), due));
    }

    @PatchMapping("/{id}/toggle")
    public ResponseEntity<TaskDto> toggleTask(@RequestHeader(value = HubGuard.HEADER, required = false) String token, @PathVariable String id) {
        requireForTask(token, id);
        return taskService.toggleTask(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTask(@RequestHeader(value = HubGuard.HEADER, required = false) String token, @PathVariable String id) {
        requireForTask(token, id);
        return taskService.deleteTask(id)
                ? ResponseEntity.noContent().build()
                : ResponseEntity.notFound().build();
    }

    @DeleteMapping("/completed")
    public List<TaskDto> clearCompleted(@RequestHeader(value = HubGuard.HEADER, required = false) String token) {
        guard.require(token, Permission.ASSIGN_TASKS);
        return taskService.clearCompleted();
    }
}
