package net.minecraft.world.storage.exception;

public class SessionLockException extends RuntimeException {
    public SessionLockException(String message) {
        super(message);
    }
}
