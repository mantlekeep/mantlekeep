package dev.mantlekeep.portal.bff.events;

/** One shell event; {@code id} is the SSE event id a reconnect resumes from, on any replica. */
public record ShellEvent(long id, String kind, String body) {}
