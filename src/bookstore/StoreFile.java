package bookstore;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public class StoreFile {
    private final Path path;

    public StoreFile(Path path) { this.path = Objects.requireNonNull(path); }

    public Path getPath() { return path; }

    BookStore openOrCreate() throws IOException {
        boolean firstRun = Files.notExists(path);
        BookStore store = firstRun ? BookStore.create() : load();
        if (firstRun) save(store);
        store.useFile(this);
        return store;
    }

    public BookStore load() throws IOException {
        return StoreFile.decode(StoreFile.readLines(path));
    }

    public void save(BookStore state) throws IOException {
        List<String> existing = null;
        if (java.nio.file.Files.exists(path)) {
            existing = StoreFile.readLines(path);
            // Validate before replacing: never seed or overwrite an empty/corrupt snapshot.
            StoreFile.decode(existing);
        }
        List<String> updated = StoreFile.encode(Objects.requireNonNull(state));
        if (existing != null) {
            if (existing.equals(updated)) return;
            rotateBackups();
        }
        StoreFile.writeLinesAtomic(path, updated);
    }

    private void rotateBackups() throws IOException {
        Path first = path.resolveSibling(path.getFileName() + ".bak.1");
        Path second = path.resolveSibling(path.getFileName() + ".bak.2");
        Path third = path.resolveSibling(path.getFileName() + ".bak.3");
        Path staged = Files.createTempFile(path.toAbsolutePath().getParent(), ".bookstore-backup-", ".tmp");
        try {
            Files.copy(path, staged, StandardCopyOption.REPLACE_EXISTING);
            Files.deleteIfExists(third);
            if (Files.exists(second)) Files.move(second, third, StandardCopyOption.REPLACE_EXISTING);
            if (Files.exists(first)) Files.move(first, second, StandardCopyOption.REPLACE_EXISTING);
            Files.move(staged, first, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(staged);
        }
    }
    public static final String DEFAULT_EMPLOYEE_ID = "NV001";
    public static final String STORE_NAME = "CỬA HÀNG SÁCH";
    public static final String FILE_VERSION = "7";
    public static final Charset TEXT_CHARSET = StandardCharsets.UTF_8;
    public static final Path DATA_DIRECTORY = Path.of("data");
    public static final Path STORE_FILE = DATA_DIRECTORY.resolve("store.txt");

    public static Path resolveStoreFile(String[] args) {
        if (args.length == 0) return STORE_FILE;
        if (args.length == 2 && args[0].equals("--data")) return Path.of(args[1]);
        throw new IllegalArgumentException("Cách chạy: Main [--data <file.txt>]");
    }
    public static Path resolveAccountFile(Path storeFile) {
        return storeFile.resolveSibling(storeFile.getFileName().toString() + ".accounts");
    }
    public static List<String> readLines(Path path) throws IOException {
        if (Files.notExists(path)) return List.of();
        return Files.readAllLines(path, StandardCharsets.UTF_8);
    }

    public static void writeLines(Path path, List<String> lines) throws IOException {
        Path parent = path.toAbsolutePath().getParent();
        if (parent != null) Files.createDirectories(parent);
        Files.write(path, lines, StandardCharsets.UTF_8);
    }

    /** Fail safely when the filesystem cannot atomically replace the snapshot. */
    public static void writeLinesAtomic(Path path, List<String> lines) throws IOException {
        Objects.requireNonNull(lines, "Lines must not be null.");
        for (String line : lines) Objects.requireNonNull(line, "A line must not be null.");
        Path target = path.toAbsolutePath();
        Path parent = target.getParent();
        Files.createDirectories(parent);
        Path temporary = Files.createTempFile(parent, ".bookstore-", ".tmp");
        try {
            Files.write(temporary, lines, StoreFile.TEXT_CHARSET);
            Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }
    public static List<String> encode(BookStore state) {
        List<String> lines = new ArrayList<>();
        List<Payroll> currentPayrolls = state.getPayrolls();
        lines.add("VERSION|" + StoreFile.FILE_VERSION);
        lines.add("SETTING|LOW_STOCK|" + state.getLowStockThreshold());
        for (Book book : state.getBooks().getAll()) {
            lines.add(String.join("|", "BOOK", book.getId(), book.getTitle(), book.getAuthor(),
                    Double.toString(book.getPrice()), Integer.toString(book.getQuantity()),
                    book.getCategory(), Double.toString(book.getPurchasePrice())));
        }
        for (Customer customer : state.getCustomers().getAll()) {
            lines.add(String.join("|", "CUSTOMER", customer.getId(), customer.getName(), customer.getPhone()));
        }
        for (Employee employee : state.getEmployees().getAll()) {
            lines.add(String.join("|", "EMPLOYEE", employee.getId(), employee.getName(), employee.getPosition(), employee.getPhone()));
        }
        for (Supplier supplier : state.getSuppliers().getAll())
            lines.add(String.join("|", "SUPPLIER", supplier.getId(), supplier.getName(), supplier.getPhone()));
        for (Promotion promotion : state.getPromotions())
            lines.add(String.join("|", "PROMOTION", promotion.getCode(), Integer.toString(promotion.getPercent()),
                    Long.toString(promotion.getMinimumSubtotal()), promotion.getValidThrough().toString(),
                    promotion.getName(), promotion.getStartsOn().toString(), Boolean.toString(promotion.isActive())));
        for (String category : state.getCategories()) lines.add("CATEGORY|" + category);
        for (WorkShift shift : state.getShifts()) lines.add(String.join("|", "SHIFT", shift.getId(),
                shift.getEmployeeId(), shift.getDate().toString(), shift.getStart().toString(),
                shift.getEnd().toString(), shift.getStatus().name()));
        for (Payroll payroll : currentPayrolls) lines.add(String.join("|", "PAYROLL", payroll.getId(),
                payroll.getEmployeeId(), payroll.getMonth().toString(), payroll.getMode().name(),
                Double.toString(payroll.getRate()), Double.toString(payroll.getQuantity()), Double.toString(payroll.getAllowance()),
                Double.toString(payroll.getDeduction()), Boolean.toString(payroll.isFinalized())));
        int details = 0;
        for (Invoice invoice : state.getInvoices().getAll()) {
            if (!invoice.isCompleted()) throw new IllegalStateException("File bán hàng chỉ lưu hóa đơn đã thanh toán.");
            String invoiceRow = String.join("|", "INVOICE", invoice.getId(), invoice.getCustomer().getId(),
                    invoice.getCustomerName(), invoice.getCustomerPhone(), invoice.getEmployee().getId(),
                    invoice.getEmployeeName(), invoice.getEmployeePosition(), invoice.getCreatedDate().toString(),
                    invoice.getCreatedAt().toString(), invoice.getPaidAt() == null ? "" : invoice.getPaidAt().toString(),
                    invoice.getStatus().name());
            invoiceRow += "|" + invoice.getPromotionCode() + "|" + invoice.getDiscount() + "|" + invoice.getShiftId();
            lines.add(invoiceRow);
            for (InvoiceDetail detail : invoice.getDetails()) {
                lines.add(String.join("|", "DETAIL", invoice.getId(), detail.getBookId(), detail.getBookTitle(),
                        Integer.toString(detail.getQuantity()), Double.toString(detail.getPrice())));
                details++;
            }
        }
        java.util.Collections.addAll(lines, state.getStockEvents());
        lines.add(String.join("|", "END", Integer.toString(state.getBooks().getAll().size()),
                Integer.toString(state.getCustomers().getAll().size()),
                Integer.toString(state.getEmployees().getAll().size()),
                Integer.toString(state.getInvoices().getAll().size()), Integer.toString(details), Integer.toString(state.getStockEvents().length),
                Integer.toString(state.getSuppliers().getAll().size()), Integer.toString(state.getCategories().size()),
                Integer.toString(state.getShifts().size()), Integer.toString(currentPayrolls.size())));
        return lines;
    }

    public static BookStore decode(List<String> lines) throws IOException {
        if (lines.size() < 2 || !(lines.get(0).equals("VERSION|1") || lines.get(0).equals("VERSION|2")
                || lines.get(0).equals("VERSION|3") || lines.get(0).equals("VERSION|4")
                || lines.get(0).equals("VERSION|5") || lines.get(0).equals("VERSION|6")
                || lines.get(0).equals("VERSION|7"))) {
            throw new IOException("File rỗng, thiếu VERSION hoặc phiên bản không được hỗ trợ.");
        }
        boolean legacy = lines.get(0).equals("VERSION|1");
        boolean version7 = lines.get(0).equals("VERSION|7");
        boolean version6 = lines.get(0).equals("VERSION|6") || version7;
        boolean version5 = lines.get(0).equals("VERSION|5") || version6;
        boolean version4 = lines.get(0).equals("VERSION|4") || version5;
        boolean timestamps = lines.get(0).equals("VERSION|3") || version4;
        List<Row> rows = new ArrayList<>();
        for (int i = 1; i < lines.size() - 1; i++) {
            String[] fields = lines.get(i).split("\\|", -1);
            int expected = switch (fields[0]) {
                case "BOOK" -> legacy ? 6 : 8;
                case "DETAIL", "STOCK" -> 6;
                case "RECEIPT" -> 8;
                case "SOURCE" -> 4;
                case "CUSTOMER" -> 4;
                case "EMPLOYEE" -> legacy ? 4 : 5;
                case "SUPPLIER" -> 4;
                case "PROMOTION" -> version5 ? 8 : version4 ? 5 : -1;
                case "CATEGORY" -> version5 ? 2 : -1;
                case "SHIFT" -> version5 ? 7 : -1;
                case "PAYROLL" -> version7 ? 10 : version6 ? 9 : version5 ? 8 : -1;
                case "INVOICE" -> version7 ? 15 : version4 && fields.length == 14 ? 14 : timestamps ? 12 : 9;
                case "SETTING" -> 3;
                default -> -1;
            };
            if (fields.length != expected) throw new IOException("Sai loại bản ghi/số cột ở dòng " + (i + 1));
            rows.add(new Row(i + 1, fields));
        }
        BookStore state = new BookStore();
        Map<String, Invoice> drafts = new LinkedHashMap<>();
        Map<String, LocalDateTime> paidTimes = new java.util.HashMap<>();
        boolean hasThreshold = false;
        for (Row row : rows) {
            String[] f = row.fields;
            try {
                switch (f[0]) {
                    case "SETTING" -> {
                        if (legacy || hasThreshold || !f[1].equals("LOW_STOCK"))
                            throw new IllegalArgumentException("Cấu hình trùng hoặc không hợp lệ.");
                        state.setLowStockThreshold(Integer.parseInt(f[2]));
                        hasThreshold = true;
                    }
                    case "BOOK" -> {
                        Book book = Book.restore(f[1], f[2], f[3], legacy ? "Chưa phân loại" : f[6], Double.parseDouble(f[4]), Integer.parseInt(f[5]));
                        if (!legacy) { book.restorePurchasePrice(Double.parseDouble(f[7])); }
                        state.getBooks().add(book);
                    }
                    case "CUSTOMER" -> {
                        if (state.getEmployees().findById(f[1]) != null)
                            throw new IllegalArgumentException("Mã người đã tồn tại: " + f[1]);
                        state.getCustomers().add(new Customer(f[1], f[2], f[3]));
                    }
                    case "EMPLOYEE" -> {
                        if (state.getCustomers().findById(f[1]) != null)
                            throw new IllegalArgumentException("Mã người đã tồn tại: " + f[1]);
                        state.getEmployees().add(legacy || f[4].isEmpty()
                            ? new Employee(f[1], f[2], f[3]) : new Employee(f[1], f[2], f[4], f[3]));
                    }
                    case "SUPPLIER" -> state.getSuppliers().add(new Supplier(f[1], f[2], f[3]));
                    case "PROMOTION" -> {
                        if (version5 && !f[7].equals("true") && !f[7].equals("false"))
                            throw new IllegalArgumentException("Trạng thái khuyến mãi không hợp lệ.");
                        state.restorePromotion(version5
                                ? new Promotion(f[1], f[5], Integer.parseInt(f[2]), Long.parseLong(f[3]),
                                    LocalDate.parse(f[6]), LocalDate.parse(f[4]), Boolean.parseBoolean(f[7]))
                                : new Promotion(f[1], Integer.parseInt(f[2]), Long.parseLong(f[3]), LocalDate.parse(f[4])));
                    }
                    case "CATEGORY" -> state.restoreCategory(f[1]);
                    case "SHIFT" -> state.restoreShift(new WorkShift(f[1], f[2], LocalDate.parse(f[3]),
                            java.time.LocalTime.parse(f[4]), java.time.LocalTime.parse(f[5]), WorkShift.Status.valueOf(f[6])));
                    case "PAYROLL" -> {
                        var month = java.time.YearMonth.parse(f[3]);
                        if (version6 && f[4].equals("SHIFT"))
                            state.restorePayroll(new Payroll(f[1], f[2], month,
                                    parseShiftCount(f[6]), Double.parseDouble(f[5]), version7 && parseBoolean(f[9])));
                        else if (version6 && !f[4].equals("HOUR"))
                            throw new IllegalArgumentException("Kiểu bảng lương không hợp lệ.");
                        else {
                            Payroll old = new Payroll(f[1], f[2], month,
                                Double.parseDouble(f[version6 ? 5 : 4]), Double.parseDouble(f[version6 ? 6 : 5]),
                                Double.parseDouble(f[version6 ? 7 : 6]), Double.parseDouble(f[version6 ? 8 : 7]));
                            state.restorePayroll(version7 ? (parseBoolean(f[9]) ? old.finalized() : old) : old.finalized());
                        }
                    }
                    case "SOURCE" -> {
                        if (state.getBooks().findById(f[1]) == null || state.getSuppliers().findById(f[2]) == null || f[3].isBlank())
                            throw new IllegalArgumentException("Nguồn cung sách không hợp lệ.");
                        state.addStockEvent(String.join("|", f));
                    }
                    case "STOCK" -> {
                        if (legacy) throw new IllegalArgumentException("STOCK chỉ có ở phiên bản 2.");
                        LocalDate.parse(f[1]);
                        if (f[2].isBlank() || Integer.parseInt(f[3]) < 0 || Integer.parseInt(f[4]) < 0 || f[5].isBlank())
                            throw new IllegalArgumentException("Nhật ký kho không hợp lệ.");
                        state.addStockEvent(String.join("|", f));
                    }
                    case "RECEIPT" -> {
                        if (!version4) throw new IllegalArgumentException("RECEIPT chỉ có ở phiên bản 4.");
                        LocalDate.parse(f[1]);
                        if (f[2].isBlank() || Integer.parseInt(f[3]) < 0 || Integer.parseInt(f[4]) <= Integer.parseInt(f[3])
                                || f[5].isBlank() || f[6].isBlank() || f[7].isBlank())
                            throw new IllegalArgumentException("Nhật ký nhập hàng không hợp lệ.");
                        state.addStockEvent(String.join("|", f));
                    }
                    case "INVOICE" -> {
                        // Independent historical people retain names/phone even after catalog edits/deletion.
                        LocalDate date = LocalDate.parse(f[8]);
                        LocalDateTime created = timestamps ? LocalDateTime.parse(f[9]) : date.atStartOfDay();
                        if (!created.toLocalDate().equals(date) || (timestamps && !f[11].equals("PAID")))
                            throw new IllegalArgumentException("Ngày lập hoặc trạng thái hóa đơn không hợp lệ.");
                        Invoice invoice = new Invoice(f[1], new Customer(f[2], f[3], f[4]),
                                new Employee(f[5], f[6], f[7]), created);
                        paidTimes.put(invoice.getId(), timestamps && !f[10].isEmpty() ? LocalDateTime.parse(f[10]) : null);
                        if (drafts.putIfAbsent(invoice.getId(), invoice) != null) {
                            throw new IllegalArgumentException("Trùng mã hóa đơn.");
                        }
                    }
                    default -> { /* Details are attached after every book/invoice is known. */ }
                }
            } catch (RuntimeException e) {
                throw invalidRow(row, e);
            }
        }
        Set<String> detailKeys = new HashSet<>();
        if (!version5) for (Book book : state.getBooks().getAll())
            if (!book.getCategory().equals("Chưa phân loại") && state.getCategories().stream().noneMatch(c -> c.equalsIgnoreCase(book.getCategory())))
                state.restoreCategory(book.getCategory());
        if (version5) for (Book book : state.getBooks().getAll())
            if (!book.getCategory().equals("Chưa phân loại")) state.requireCategory(book);
        int detailCount = 0;
        for (Row row : rows) {
            String[] f = row.fields;
            if (!f[0].equals("DETAIL")) continue;
            try {
                String invoiceId = normalizeId(f[1]);
                Invoice invoice = drafts.get(invoiceId);
                if (invoice == null) throw new IllegalArgumentException("Chi tiết không có hóa đơn.");
                String bookId = normalizeId(f[2]);
                if (!detailKeys.add(invoiceId + "|" + bookId)) {
                    throw new IllegalArgumentException("Trùng sách trong hóa đơn.");
                }
                int quantity = Integer.parseInt(f[4]);
                double price = Double.parseDouble(f[5]);
                Book book = state.getBooks().findById(bookId);
                if (book == null) book = Book.create(bookId, f[3], "Lưu trữ", price, 0);
                invoice.addDetail(new InvoiceDetail(book, quantity, price, f[3]));
                detailCount++;
            } catch (RuntimeException e) {
                throw invalidRow(row, e);
            }
        }
        try {
            for (Row row : rows) {
                String[] f = row.fields;
                if (f[0].equals("INVOICE") && (f.length == 14 || f.length == 15) && !f[12].isBlank()) {
                    drafts.get(normalizeId(f[1])).restorePromotion(f[12], Double.parseDouble(f[13]));
                }
                if (f[0].equals("INVOICE") && f.length == 15 && !f[14].isBlank()) {
                    Invoice invoice = drafts.get(normalizeId(f[1]));
                    WorkShift shift = state.getShifts().stream().filter(s -> s.hasId(f[14])).findFirst()
                            .orElseThrow(() -> new IllegalArgumentException("Hóa đơn liên kết ca không tồn tại: " + f[14]));
                    if (!shift.getEmployeeId().equalsIgnoreCase(invoice.getEmployee().getId())
                            || !shift.getDate().equals(invoice.getCreatedDate())
                            || invoice.getCreatedAt().toLocalTime().isBefore(shift.getStart())
                            || !invoice.getCreatedAt().toLocalTime().isBefore(shift.getEnd()))
                        throw new IllegalArgumentException("Hóa đơn liên kết sai ca.");
                    invoice.setShiftId(shift.getId());
                }
            }
            for (Invoice invoice : drafts.values()) {
                invoice.restorePaidAt(paidTimes.get(invoice.getId()));
                state.getInvoices().add(invoice);
            }
            String[] end = lines.get(lines.size() - 1).split("\\|", -1);
            if ((!legacy && !hasThreshold) || end.length != (version5 ? 11 : version4 ? 8 : legacy ? 6 : 7) || !end[0].equals("END")
                    || Integer.parseInt(end[1]) != state.getBooks().getAll().size()
                    || Integer.parseInt(end[2]) != state.getCustomers().getAll().size()
                    || Integer.parseInt(end[3]) != state.getEmployees().getAll().size()
                    || Integer.parseInt(end[4]) != state.getInvoices().getAll().size()
                    || Integer.parseInt(end[5]) != detailCount
                    || (!legacy && Integer.parseInt(end[6]) != state.getStockEvents().length)
                    || (version4 && Integer.parseInt(end[7]) != state.getSuppliers().getAll().size())
                    || (version5 && (Integer.parseInt(end[8]) != state.getCategories().size()
                        || Integer.parseInt(end[9]) != state.getShifts().size()
                        || Integer.parseInt(end[10]) != state.storedPayrolls().size()))) {
                throw new IllegalArgumentException("Thiếu END hoặc số bản ghi không khớp.");
            }
        } catch (RuntimeException e) {
            throw new IOException("File chưa đầy đủ hoặc hóa đơn rỗng: " + e.getMessage(), e);
        }
        return state;
    }

    private static String normalizeId(String id) { return id.trim().toUpperCase(Locale.ROOT); }

    private static int parseShiftCount(String value) {
        double count = Double.parseDouble(value);
        if (!Double.isFinite(count) || count < 0 || count > Integer.MAX_VALUE || count != Math.rint(count))
            throw new IllegalArgumentException("Số ca trong bảng lương không hợp lệ.");
        return (int) count;
    }

    private static boolean parseBoolean(String value) {
        if (!value.equals("true") && !value.equals("false")) throw new IllegalArgumentException("Trạng thái bảng lương không hợp lệ.");
        return Boolean.parseBoolean(value);
    }

    private static IOException invalidRow(Row row, RuntimeException cause) {
        return new IOException("Dữ liệu lỗi ở dòng " + row.number + ": " + cause.getMessage(), cause);
    }

    private record Row(int number, String[] fields) { }

    public boolean exists() { return Files.exists(path); }
    public AccountList loadAccounts() throws IOException {
        var lines = StoreFile.readLines(path);
        AccountList repository = decodeAccounts(lines);
        boolean hasLegacyRecoveryField = lines.stream().skip(1).limit(Math.max(0, lines.size() - 2L))
                .anyMatch(line -> line.startsWith("ACCOUNT|") && line.split("\\|", -1).length == 9);
        if (hasLegacyRecoveryField) save(repository);
        return repository;
    }
    public void save(AccountList repository) throws IOException {
        if (Files.exists(path)) decodeAccounts(StoreFile.readLines(path));
        StoreFile.writeLinesAtomic(path, encodeAccounts(repository));
    }

    public static List<String> encodeAccounts(AccountList repository) {
        List<String> lines = new ArrayList<>();
        lines.add("ACCOUNTS|1");
        for (Account a : repository.getAll()) lines.add(String.join("|", "ACCOUNT", a.getId(), a.getUsername(),
                a.getPasswordHash(), a.getRole().name(), a.getEmployeeId(), Boolean.toString(a.isActive()),
                Boolean.toString(a.mustChangePassword())));
        lines.add("END|" + repository.getAll().size());
        return lines;
    }
    public static AccountList decodeAccounts(List<String> lines) throws IOException {
        if (lines.size() < 2 || !"ACCOUNTS|1".equals(lines.get(0))) throw new IOException("File tài khoản sai header hoặc phiên bản.");
        AccountList result = new AccountList();
        try {
            for (int i = 1; i < lines.size() - 1; i++) {
                String[] f = lines.get(i).split("\\|", -1);
                if ((f.length != 8 && f.length != 9) || !f[0].equals("ACCOUNT")) throw new IllegalArgumentException("Sai cấu trúc tài khoản.");
                if (!(f[6].equals("true") || f[6].equals("false")) || !(f[7].equals("true") || f[7].equals("false")))
                    throw new IllegalArgumentException("Trạng thái tài khoản không hợp lệ.");
                if (!validHash(f[3])) throw new IllegalArgumentException("Mã băm mật khẩu bị lỗi.");
                result.add(new Account(f[1], f[2], f[3], Account.Role.valueOf(f[4]), f[5], Boolean.parseBoolean(f[6]),
                        Boolean.parseBoolean(f[7])));
            }
            String[] end = lines.get(lines.size() - 1).split("\\|", -1);
            if (end.length != 2 || !end[0].equals("END") || Integer.parseInt(end[1]) != result.getAll().size())
                throw new IllegalArgumentException("END hoặc số tài khoản không khớp.");
        } catch (RuntimeException e) { throw new IOException("File tài khoản không hợp lệ: " + e.getMessage(), e); }
        if (result.getAll().stream().noneMatch(a -> a.getRole() == Account.Role.ADMIN && a.isActive()))
            throw new IOException("File phải có ít nhất một Admin đang hoạt động.");
        return result;
    }
    private static boolean validHash(String value) {
        try {
            String[] parts = value.split("\\$", -1);
            if (parts.length != 3) return false;
            int rounds = Integer.parseInt(parts[0]);
            byte[] salt = java.util.Base64.getUrlDecoder().decode(parts[1]);
            byte[] hash = java.util.Base64.getUrlDecoder().decode(parts[2]);
            return rounds >= 100_000 && rounds <= 2_000_000 && salt.length >= 16 && hash.length == 32;
        } catch (RuntimeException e) { return false; }
    }
}
