package bookstore;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.Duration;
import java.util.Objects;

public class WorkShift implements BookStore.Identifiable {
    public enum Status { SCHEDULED, COMPLETED, CANCELLED }
    public enum Slot {
        MORNING(LocalTime.of(8, 0), LocalTime.of(14, 0)),
        AFTERNOON(LocalTime.of(14, 0), LocalTime.of(20, 0));
        private final LocalTime start, end;
        Slot(LocalTime start, LocalTime end) { this.start = start; this.end = end; }
        public LocalTime getStart() { return start; }
        public LocalTime getEnd() { return end; }
        public String label() { return this == MORNING ? "Ca sáng" : "Ca chiều"; }
    }
    private final String id;
    private final String employeeId;
    private final LocalDate date;
    private final LocalTime start;
    private final LocalTime end;
    private final Status status;

    public WorkShift(String id, String employeeId, LocalDate date, Slot slot, Status status) {
        this(id, employeeId, date, Objects.requireNonNull(slot).getStart(), slot.getEnd(), status);
    }

    public WorkShift(String id, String employeeId, LocalDate date, LocalTime start, LocalTime end, Status status) {
        this.id = InputHelper.id(id);
        this.employeeId = InputHelper.id(employeeId);
        this.date = Objects.requireNonNull(date, "Ngày làm không hợp lệ.");
        this.start = Objects.requireNonNull(start, "Giờ bắt đầu không hợp lệ.");
        this.end = Objects.requireNonNull(end, "Giờ kết thúc không hợp lệ.");
        if (!end.isAfter(start)) throw new IllegalArgumentException("Giờ kết thúc phải sau giờ bắt đầu.");
        this.status = Objects.requireNonNull(status, "Trạng thái ca không hợp lệ.");
    }
    public String getId() { return id; }
    public String getEmployeeId() { return employeeId; }
    public LocalDate getDate() { return date; }
    public LocalTime getStart() { return start; }
    public LocalTime getEnd() { return end; }
    public Status getStatus() { return status; }
    public boolean isWorkedBy(java.time.LocalDateTime time) {
        return status != Status.CANCELLED && !date.atTime(end).isAfter(Objects.requireNonNull(time));
    }
    public Status statusAt(java.time.LocalDateTime time) {
        return status == Status.CANCELLED ? Status.CANCELLED
                : isWorkedBy(time) ? Status.COMPLETED : Status.SCHEDULED;
    }
    public Slot getSlot() {
        for (Slot slot : Slot.values()) if (start.equals(slot.start) && end.equals(slot.end)) return slot;
        return null;
    }
    public boolean contains(java.time.LocalDateTime time) {
        return status != Status.CANCELLED && date.equals(time.toLocalDate())
                && !time.toLocalTime().isBefore(start) && time.toLocalTime().isBefore(end);
    }
    public double getHours() { return Duration.between(start, end).toMinutes() / 60.0; }
    public boolean overlaps(WorkShift other) {
        return status != Status.CANCELLED && other.status != Status.CANCELLED
                && employeeId.equalsIgnoreCase(other.employeeId) && date.equals(other.date)
                && start.isBefore(other.end) && other.start.isBefore(end);
    }
}
