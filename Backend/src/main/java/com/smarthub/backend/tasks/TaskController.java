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

    /** Swoje zadania (albo "Wszyscy") = OWN_TASKS; cudze = ASSIGN_TASKS (rodzic). */
    private void requireFor(String token, String taskOwner) {
        String me = guard.primaryName(token);
        boolean own = taskOwner == null || taskOwner.isBlank() || taskOwner.equalsIgnoreCase("Wszyscy")
                || (me != null && taskOwner.equalsIgnoreCase(me));
        guard.require(token, own ? Permission.OWN_TASKS : Permission.ASSIGN_TASKS);
    }

    private String ownerOf(String id) {
        return taskService.getAllTasks().stream().filter(t -> t.id().equals(id)).map(TaskDto::owner).findFirst().orElse(null);
    }

    public record CreateTaskRequest(String title, String owner, String time) {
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
        requireFor(token, body.owner());
        String owner = body.owner() == null || body.owner().isBlank() ? guard.primaryName(token) : body.owner();
        return ResponseEntity.ok(taskService.addTask(body.title(), owner, body.time()));
    }

    @PatchMapping("/{id}/toggle")
    public ResponseEntity<TaskDto> toggleTask(@RequestHeader(value = HubGuard.HEADER, required = false) String token, @PathVariable String id) {
        requireFor(token, ownerOf(id));
        return taskService.toggleTask(id)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteTask(@RequestHeader(value = HubGuard.HEADER, required = false) String token, @PathVariable String id) {
        requireFor(token, ownerOf(id));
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
