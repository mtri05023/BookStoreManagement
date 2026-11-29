package bookstore;

import java.time.YearMonth;
import java.util.Collection;

public class Payroll implements BookStore.Identifiable {
    public static final double PAY_PER_SHIFT = 200_000;
    public enum Mode { SHIFT, HOUR }
    private final String id;
    private final String employeeId;
    private final YearMonth month;
    private final Mode mode;
    private final double rate;
    private final double quantity;
    private final double allowance;
    private final double deduction;
    private final double total;
    private final boolean finalized;

    /** Historical hourly payrolls remain readable. New payrolls use the shift constructor. */
    public Payroll(String id, String employeeId, YearMonth month, double hourlyRate,
                   double totalHours, double allowance, double deduction) {
        this(id, employeeId, month, Mode.HOUR, hourlyRate, totalHours, allowance, deduction);
    }
    public Payroll(String id, String employeeId, YearMonth month, int shiftCount, double payPerShift) {
        this(id, employeeId, month, shiftCount, payPerShift, false);
    }
    public Payroll(String id, String employeeId, YearMonth month, int shiftCount, double payPerShift, boolean finalized) {
        this(id, employeeId, month, Mode.SHIFT, payPerShift, shiftCount, 0, 0, finalized);
    }
    private Payroll(String id, String employeeId, YearMonth month, Mode mode, double rate,
                    double quantity, double allowance, double deduction) {
        this(id, employeeId, month, mode, rate, quantity, allowance, deduction, false);
    }
    private Payroll(String id, String employeeId, YearMonth month, Mode mode, double rate,
                    double quantity, double allowance, double deduction, boolean finalized) {
        this.id = InputHelper.id(id);
        this.employeeId = InputHelper.id(employeeId);
        this.month = java.util.Objects.requireNonNull(month);
        this.mode = java.util.Objects.requireNonNull(mode);
        this.finalized = finalized;
        if (!Double.isFinite(rate) || rate <= 0 || !Double.isFinite(quantity) || quantity < 0
                || mode == Mode.SHIFT && quantity != Math.rint(quantity)
                || !Double.isFinite(allowance) || allowance < 0 || !Double.isFinite(deduction) || deduction < 0)
            throw new IllegalArgumentException("Thông tin bảng lương không hợp lệ.");
        this.rate = rate; this.quantity = quantity;
        this.allowance = allowance; this.deduction = deduction;
        this.total = rate * quantity + allowance - deduction;
        if (!Double.isFinite(total) || total < 0) throw new IllegalArgumentException("Tổng lương không hợp lệ.");
    }
    public static int shiftsFor(String employeeId, YearMonth month, Collection<WorkShift> shifts) {
        return shiftsFor(employeeId, month, shifts, java.time.LocalDateTime.now());
    }
    public static int shiftsFor(String employeeId, YearMonth month, Collection<WorkShift> shifts,
                                java.time.LocalDateTime now) {
        int count = 0;
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (WorkShift shift : shifts) if (shift.isWorkedBy(now)
                && shift.getEmployeeId().equalsIgnoreCase(employeeId)
                && YearMonth.from(shift.getDate()).equals(month) && seen.add(shift.getId())) count++;
        return count;
    }
    public String getId() { return id; }
    public String getEmployeeId() { return employeeId; }
    public YearMonth getMonth() { return month; }
    public Mode getMode() { return mode; }
    public double getRate() { return rate; }
    public double getQuantity() { return quantity; }
    public int getShiftCount() { return mode == Mode.SHIFT ? (int) quantity : 0; }
    public double getAllowance() { return allowance; }
    public double getDeduction() { return deduction; }
    public double getTotal() { return total; }
    public boolean isFinalized() { return finalized; }
    public Payroll finalized() {
        return new Payroll(id, employeeId, month, mode, rate, quantity, allowance, deduction, true);
    }
}
