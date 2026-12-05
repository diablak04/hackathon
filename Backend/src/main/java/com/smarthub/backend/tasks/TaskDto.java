package com.smarthub.backend.tasks;

public record TaskDto(
        String id,
        String title,
        String owner,
        /** id domownika (household_members) albo null = "Wszyscy" */
        String ownerId,
        String time,
        boolean done,
        String dueDate
) {
    public static TaskDto from(HubTask entity) {
        return new TaskDto(
                entity.getId().toString(),
                entity.getTitle(),
                entity.getOwner(),
                entity.getOwnerId() == null ? null : entity.getOwnerId().toString(),
                entity.getTimeLabel(),
                entity.isCompleted(),
                entity.getDueDate().toString()
        );
    }
}
