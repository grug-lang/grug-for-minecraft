package net.minecraft.util.crash;

public class CrashReport {
    public final String description;
    public final Throwable exception;

    public CrashReport(String description, Throwable exception) {
        this.description = description;
        this.exception = exception;
    }
}
