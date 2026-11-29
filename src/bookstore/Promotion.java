package bookstore;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;

public final class Promotion {
    public static final Promotion GIAM10 = new Promotion("GIAM10", "Giảm 10%", 10, 200_000,
            LocalDate.MIN, LocalDate.of(2099, 12, 31), true);

    private final String code;
    private final int percent;
    private final long minimumSubtotal;
    private final LocalDate validThrough;
    private final LocalDate startsOn;
    private final String name;
    private final boolean active;

    public Promotion(String code, int percent, long minimumSubtotal, LocalDate validThrough) {
        this(code, code, percent, minimumSubtotal, LocalDate.MIN, validThrough, true);
    }
    public Promotion(String code, String name, int percent, long minimumSubtotal,
                     LocalDate startsOn, LocalDate validThrough, boolean active) {
        this.code = normalizeCode(code);
        this.name = InputHelper.text(name, "Tên khuyến mãi");
        if (percent < 1 || percent >= 100 || minimumSubtotal < 0)
            throw new IllegalArgumentException("Điều kiện khuyến mãi không hợp lệ.");
        this.percent = percent;
        this.minimumSubtotal = minimumSubtotal;
        this.validThrough = Objects.requireNonNull(validThrough);
        this.startsOn = Objects.requireNonNull(startsOn);
        if (startsOn.isAfter(validThrough)) throw new IllegalArgumentException("Ngày bắt đầu sau ngày hết hạn.");
        this.active = active;
    }

    public String getCode() { return code; }
    public int getPercent() { return percent; }
    public long getMinimumSubtotal() { return minimumSubtotal; }
    public LocalDate getValidThrough() { return validThrough; }
    public LocalDate getStartsOn() { return startsOn; }
    public String getName() { return name; }
    public boolean isActive() { return active; }
    public boolean isEffective(LocalDate date) { return active && !date.isBefore(startsOn) && !date.isAfter(validThrough); }

    public double discountFor(double subtotal, LocalDate date) {
        if (!isEffective(date)) throw new IllegalArgumentException("Mã khuyến mãi không trong thời gian hiệu lực.");
        if (!Double.isFinite(subtotal) || subtotal <= 0 || subtotal < minimumSubtotal)
            throw new IllegalArgumentException("Đơn hàng phải từ " + minimumSubtotal + " VNĐ để dùng mã " + code + ".");
        return Math.min(10_000, BigDecimal.valueOf(subtotal).multiply(BigDecimal.valueOf(percent))
                .movePointLeft(2).setScale(0, RoundingMode.DOWN).doubleValue());
    }

    static String normalizeCode(String code) {
        String normalized = Objects.requireNonNull(code).trim().toUpperCase(Locale.ROOT);
        if (!normalized.matches("[A-Z0-9_-]{1,32}"))
            throw new IllegalArgumentException("Mã khuyến mãi không hợp lệ.");
        return normalized;
    }
}
