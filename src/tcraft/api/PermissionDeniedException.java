package tcraft.api;

// Thrown when a plugin API call needs a permission the user denied.
public final class PermissionDeniedException extends RuntimeException {

    private static final long serialVersionUID = 1L;
    private final String permission;

    public PermissionDeniedException(String permission) {
        super("Permission denied: " + permission);
        this.permission = permission;
    }

    public String permission() {
        return permission;
    }
}
