package com.portfolio.dq.model;

import java.util.Objects;

/** Result of parsing one displayed value: OK with a value, MISSING (blank/placeholder) or INVALID with a reason. */
public final class ParsedValue<T> {

    public enum Status { OK, MISSING, INVALID }

    private final Status status;
    private final T value;
    private final String raw;
    private final String reason;

    private ParsedValue(Status status, T value, String raw, String reason) {
        this.status = status;
        this.value = value;
        this.raw = raw;
        this.reason = reason;
    }

    public static <T> ParsedValue<T> ok(T value, String raw) {
        return new ParsedValue<>(Status.OK, Objects.requireNonNull(value, "value"), raw, null);
    }

    public static <T> ParsedValue<T> missing(String raw) {
        return new ParsedValue<>(Status.MISSING, null, raw, "no value");
    }

    public static <T> ParsedValue<T> invalid(String raw, String reason) {
        return new ParsedValue<>(Status.INVALID, null, raw, Objects.requireNonNull(reason, "reason"));
    }

    public Status status() { return status; }
    public boolean isOk() { return status == Status.OK; }
    public T value() { return value; }
    public String raw() { return raw; }
    public String reason() { return reason; }

    @Override
    public String toString() {
        return status == Status.OK ? String.valueOf(value) : status + "(" + raw + ": " + reason + ")";
    }
}
