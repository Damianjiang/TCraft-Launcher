package tcraft;

import tcraft.api.LauncherEvents;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

public final class Tasks {

    private static final AtomicLong NEXT_ID = new AtomicLong();

    public enum State { RUNNING, DONE, FAILED, CANCELED }

    public static class SubTask {
        public final String name;
        public volatile State state = State.RUNNING;
        public volatile double progress;

        public SubTask(String name) {
            this.name = name;
        }
    }

    public static class Task {
        public final String id = "task-" + NEXT_ID.incrementAndGet();
        public final String title;
        public final long created = System.currentTimeMillis();
        public volatile State state = State.RUNNING;
        public volatile double progress;
        public volatile String stage = "准备中";
        public volatile String speed = "";
        public volatile int remainingFiles;
        public volatile int threads;
        public volatile boolean canceled;
        public volatile String error;
        public volatile Runnable onCancel;
        private final AtomicBoolean cancelGuard = new AtomicBoolean();
        public volatile String pendingText = "";
        public volatile Runnable pendingAction;
        public final List<SubTask> subs = new CopyOnWriteArrayList<>();

        public Task(String title) {
            this.title = title;
        }

        public void cancel() {
            // CAS makes the cancel transition atomic; onCancel runs at most once even from two threads
            if (!cancelGuard.compareAndSet(false, true)) return;
            canceled = true;
            stage = "正在取消…";
            Plugins.emit(LauncherEvents.TASK_CANCEL_REQUESTED, "id", id,
                    "title", title == null ? "" : title);
            if (onCancel != null) onCancel.run();
        }
    }

    public static final Tasks INSTANCE = new Tasks();
    public final List<Task> list = new CopyOnWriteArrayList<>();

    private Tasks() {
    }

    public void add(Task task) {
        list.add(0, task);
        trim();
        Plugins.emit(LauncherEvents.TASK_ADDED, "id", task.id,
                "title", task.title == null ? "" : task.title,
                "state", task.state.name().toLowerCase(java.util.Locale.ROOT),
                "progress", task.progress,
                "stage", task.stage == null ? "" : task.stage);
    }

    // Central completion hook so plugins see every task finish, fail, or cancel.
    public static void finish(Task task, State state) {
        if (task == null || state == null) return;
        State previous = task.state;
        if (previous == state) return;
        task.state = state;
        String event = switch (state) {
            case DONE -> LauncherEvents.TASK_COMPLETE;
            case FAILED -> LauncherEvents.TASK_FAILED;
            case CANCELED -> LauncherEvents.TASK_CANCELED;
            default -> "";
        };
        if (event.isEmpty()) return;
        // Defer one tick so callers finish updating stage and error before the snapshot is sent.
        Runnable notify = () -> Plugins.emit(event, "id", task.id,
                "title", task.title == null ? "" : task.title,
                "state", state.name().toLowerCase(java.util.Locale.ROOT),
                "progress", task.progress,
                "stage", task.stage == null ? "" : task.stage,
                "error", task.error == null ? "" : task.error);
        try {
            javafx.application.Platform.runLater(notify);
        } catch (IllegalStateException ignored) {
        }
    }

    // Failed and canceled count as finished; keep at most 40.
    private static final int MAX_FINISHED = 40;

    private void trim() {
        // add() may run on worker threads; snapshot first and remove by value, so two
        // concurrent trims cannot hit IndexOutOfBounds on a shifting list
        List<Task> finished = new ArrayList<>();
        for (Task t : list) if (t.state != State.RUNNING) finished.add(t);
        int drop = finished.size() - MAX_FINISHED;
        if (drop <= 0) return;
        // List head holds the newest, so the tail is the oldest entry to drop first
        int i = finished.size() - 1;
        while (i >= 0 && drop > 0) {
            if (list.remove(finished.get(i))) drop--;
            i--;
        }
    }

    public boolean hasActive() {
        return !active().isEmpty();
    }

    public List<Task> active() {
        List<Task> out = new ArrayList<>();
        for (Task t : list) if (t.state == State.RUNNING) out.add(t);
        return out;
    }

    public double overall() {
        double sum = 0;
        int active = 0;
        boolean done = false;
        boolean failed = false;
        for (Task t : list) {
            switch (t.state) {
                case RUNNING -> {
                    sum += Math.max(0, Math.min(1, t.progress));
                    active++;
                }
                case DONE -> done = true;
                case FAILED -> failed = true;
                default -> {
                }
            }
        }
        if (active > 0) return sum / active;
        if (done && !failed) return 1;
        // An empty task shows 100%.
        return list.isEmpty() ? 1 : 0;
    }

    public void clearFinished() {
        list.removeIf(t -> t.state != State.RUNNING);
    }

    public void removeFinished(java.util.Collection<Task> tasks) {
        if (tasks == null || tasks.isEmpty()) return;
        for (Task t : tasks) {
            if (t.state != State.RUNNING) list.remove(t);
        }
    }
}
