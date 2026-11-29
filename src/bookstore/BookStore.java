package bookstore;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.Map;

public class BookStore {
    public interface Identifiable {
        String getId();

        default boolean hasId(String id) {
            return id != null && !id.isBlank() && getId().equalsIgnoreCase(id.trim());
        }
    }

    private final BookList books;
    private final CustomerList customers;
    private final EmployeeList employees;
    private final InvoiceList invoices;
    private final SupplierList suppliers;
    private final java.util.Map<String, Promotion> promotions = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, WorkShift> shifts = new java.util.LinkedHashMap<>();
    private final java.util.Map<String, Payroll> payrolls = new java.util.LinkedHashMap<>();
    private final java.util.List<String> categories = new java.util.ArrayList<>();
    private java.time.Clock clock = java.time.Clock.systemDefaultZone();
    LocalDateTime now() { return LocalDateTime.now(clock); }
    void useClock(java.time.Clock value) { clock = java.util.Objects.requireNonNull(value); }

    private String[] stockEvents = new String[4];
    private int eventCount;
    private int lowStockThreshold = 5;
    public int getLowStockThreshold() { return lowStockThreshold; }
    public void setLowStockThreshold(int value) {
        if (value < 0) throw new IllegalArgumentException("Ngưỡng cảnh báo không được âm.");
        lowStockThreshold = value;
    }
    public String[] getStockEvents() { return java.util.Arrays.copyOf(stockEvents, eventCount); }
    public void addStockEvent(String row) {
        if (eventCount == stockEvents.length) stockEvents = java.util.Arrays.copyOf(stockEvents, stockEvents.length * 2);
        stockEvents[eventCount++] = row;
    }
    public void restore(BookStore snapshot) {
        customers.replaceAll(snapshot.customers.getAll().toArray(new Customer[0]));
        employees.replaceAll(snapshot.employees.getAll().toArray(new Employee[0]));
        books.replaceAll(snapshot.getBooks().getAll().toArray(new Book[0]));
        invoices.replaceAll(snapshot.getInvoices().getAll().toArray(new Invoice[0]));
        suppliers.replaceAll(snapshot.getSuppliers().getAll().toArray(new Supplier[0]));
        promotions.clear();
        promotions.putAll(snapshot.promotions);
        shifts.clear(); shifts.putAll(snapshot.shifts);
        payrolls.clear(); payrolls.putAll(snapshot.payrolls);
        categories.clear(); categories.addAll(snapshot.categories);
        stockEvents = java.util.Arrays.copyOf(snapshot.getStockEvents(), Math.max(4, snapshot.eventCount));
        eventCount = snapshot.eventCount;
        lowStockThreshold = snapshot.lowStockThreshold;
    }
    public BookStore() {
        books = new BookList();
        customers = new CustomerList();
        employees = new EmployeeList();
        invoices = new InvoiceList();
        invoices.bind(books, customers, employees);
        suppliers = new SupplierList();
    }

    public BookList getBooks() { return books; }
    public CustomerList getCustomers() { return customers; }
    public EmployeeList getEmployees() { return employees; }
    public InvoiceList getInvoices() { return invoices; }
    public SupplierList getSuppliers() { return suppliers; }
    public java.util.List<Promotion> getPromotions() { return java.util.List.copyOf(promotions.values()); }
    public java.util.List<WorkShift> getShifts() { return java.util.List.copyOf(shifts.values()); }
    public String nextShiftId(LocalDate date, WorkShift.Slot slot) {
        java.util.Objects.requireNonNull(date, "Ngày làm không hợp lệ.");
        java.util.Objects.requireNonNull(slot, "Khung ca không hợp lệ.");
        return date.format(java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu"))
                + (slot == WorkShift.Slot.MORNING ? "/1" : "/2");
    }
    public java.util.List<Payroll> getPayrolls() {
        refreshPayrolls();
        return storedPayrolls();
    }
    java.util.List<Payroll> storedPayrolls() { return java.util.List.copyOf(payrolls.values()); }
    public boolean hasShiftToday(String employeeId, LocalDate date) {
        return shifts.values().stream().anyMatch(s -> s.getEmployeeId().equalsIgnoreCase(employeeId)
                && s.getDate().equals(date) && s.getStatus() == WorkShift.Status.SCHEDULED);
    }
    public void requireWorkingShift(String employeeId, LocalDateTime time) {
        if (findWorkingShift(employeeId, time) == null)
            throw new SecurityException("Bạn chưa được phân ca vào thời điểm này. Cần đăng nhập lại khi có ca hợp lệ.");
    }
    public WorkShift findWorkingShift(String employeeId, LocalDateTime time) {
        return shifts.values().stream().filter(s -> s.getSlot() != null
                && s.getEmployeeId().equalsIgnoreCase(employeeId) && s.contains(time))
                .findFirst().orElse(null);
    }
    public java.util.List<String> getCategories() { return java.util.List.copyOf(categories); }
    void restoreCategory(String value) { addCategoryInternal(value); }
    private String addCategoryInternal(String value) {
        String name = InputHelper.text(value, "Tên thể loại");
        if (name.equalsIgnoreCase("Chưa phân loại")) throw new IllegalArgumentException("Tên thể loại đã được dành riêng.");
        if (categories.stream().anyMatch(c -> c.equalsIgnoreCase(name))) throw new IllegalArgumentException("Tên thể loại đã tồn tại.");
        categories.add(name); return name;
    }
    public void addCategory(String value) {
        AccountList.require(AccountList.Permission.MANAGE_BOOKS);
        changeInternal(() -> addCategoryInternal(value));
    }
    public void renameCategory(String oldName, String newName) {
        AccountList.require(AccountList.Permission.MANAGE_BOOKS);
        changeInternal(() -> {
            int index = categories.indexOf(oldName);
            if (index < 0) throw new IllegalArgumentException("Không tìm thấy thể loại.");
            String name = InputHelper.text(newName, "Tên thể loại");
            if (name.equalsIgnoreCase("Chưa phân loại")) throw new IllegalArgumentException("Tên thể loại đã được dành riêng.");
            if (categories.stream().anyMatch(c -> !c.equals(oldName) && c.equalsIgnoreCase(name)))
                throw new IllegalArgumentException("Tên thể loại đã tồn tại.");
            categories.set(index, name);
            var items = books.getAll().toArray(new Book[0]);
            for (int i = 0; i < items.length; i++) if (items[i].getCategory().equals(oldName)) {
                Book old = items[i];
                items[i] = Book.restore(old.getId(), old.getTitle(), old.getAuthor(), name, old.getPrice(), old.getQuantity());
                items[i].restorePurchasePrice(old.getPurchasePrice());
            }
            books.replaceAll(items);
        });
    }
    public void deleteCategory(String name) {
        AccountList.require(AccountList.Permission.MANAGE_BOOKS);
        changeInternal(() -> {
            if (!categories.contains(name)) throw new IllegalArgumentException("Không tìm thấy thể loại.");
            if (books.getAll().stream().anyMatch(b -> b.getCategory().equals(name)))
                throw new IllegalStateException("Thể loại đang được sách sử dụng. Hãy đổi thể loại sách trước khi xóa.");
            categories.remove(name);
        });
    }
    public void requireCategory(Book book) {
        if (book == null || book.getCategory().equals("Chưa phân loại"))
            throw new IllegalArgumentException("Sách phải có thể loại. Vui lòng chọn hoặc thêm thể loại mới.");
        if (categories.stream().noneMatch(c -> c.equals(book.getCategory())))
            throw new IllegalArgumentException("Thể loại sách không có trong danh sách.");
    }
    void restoreShift(WorkShift shift) { putShift(shift, false); }
    public void saveShift(WorkShift shift) {
        AccountList.require(AccountList.Permission.MANAGE_EMPLOYEES);
        AccountList.requireShiftAccount(shift.getEmployeeId());
        changeInternal(() -> {
            if (!shifts.containsKey(shift.getId())) throw new IllegalArgumentException("Không tìm thấy ca cần sửa.");
            WorkShift previous = shifts.get(shift.getId());
            requireCurrentShiftMonth(previous.getDate());
            if (!previous.getDate().equals(shift.getDate()) || !previous.getStart().equals(shift.getStart())
                    || !previous.getEnd().equals(shift.getEnd()) || previous.getStatus() != shift.getStatus())
                throw new IllegalArgumentException("Sửa ca chỉ được thay nhân viên; ngày, khung giờ và trạng thái phải giữ nguyên.");
            if (previous.getStatus() == WorkShift.Status.CANCELLED)
                throw new IllegalStateException("Ca đã hủy; không thể thay nhân viên của ca lịch sử.");
            requireOpenPayroll(previous.getEmployeeId(), YearMonth.from(previous.getDate()));
            requireOpenPayroll(shift.getEmployeeId(), YearMonth.from(shift.getDate()));
            if (hasInvoiceForShift(previous) && !previous.getEmployeeId().equals(shift.getEmployeeId()))
                throw new IllegalStateException("Ca " + previous.getId() + " đã có hóa đơn; không thể đổi nhân viên.");
            requireStandardShift(shift);
            putShift(shift, true);
            syncPayroll(previous.getEmployeeId(), YearMonth.from(previous.getDate()), true, now());
            syncPayroll(shift.getEmployeeId(), YearMonth.from(shift.getDate()), true, now());
        });
    }
    private void putShift(WorkShift shift, boolean replace) {
        if (employees.findById(shift.getEmployeeId()) == null) throw new IllegalArgumentException("Không tìm thấy nhân viên.");
        if (!replace && shifts.containsKey(shift.getId())) throw new IllegalArgumentException("Mã ca đã tồn tại.");
        for (WorkShift existing : shifts.values()) if (!existing.getId().equals(shift.getId())
                && existing.getStatus() != WorkShift.Status.CANCELLED && shift.getStatus() != WorkShift.Status.CANCELLED
                && existing.getDate().equals(shift.getDate())
                && shift.getStart().isBefore(existing.getEnd()) && existing.getStart().isBefore(shift.getEnd()))
            throw new IllegalArgumentException("Khung ca này đã có nhân viên; không được phân trùng thời gian.");
        shifts.put(shift.getId(), shift);
    }
    private void requireStandardShift(WorkShift shift) {
        if (shift.getSlot() == null) throw new IllegalArgumentException("Chỉ được dùng ca sáng 08:00–14:00 hoặc ca chiều 14:00–20:00.");
    }
    private void requireCurrentShiftMonth(LocalDate date) {
        if (YearMonth.from(date).isBefore(YearMonth.from(now())))
            throw new IllegalStateException("Không thể thêm, sửa hoặc xóa ca của tháng trước: " + date + ".");
    }
    private boolean hasInvoiceForShift(WorkShift shift) {
        return invoices.getAll().stream().anyMatch(invoice -> invoice.getShiftId().equalsIgnoreCase(shift.getId())
                || invoice.getShiftId().isBlank() && invoice.getEmployee().getId().equalsIgnoreCase(shift.getEmployeeId())
                    && invoice.getCreatedDate().equals(shift.getDate())
                    && !invoice.getCreatedAt().toLocalTime().isBefore(shift.getStart())
                    && invoice.getCreatedAt().toLocalTime().isBefore(shift.getEnd()));
    }
    public void addShift(WorkShift shift) {
        AccountList.require(AccountList.Permission.MANAGE_EMPLOYEES);
        AccountList.requireShiftAccount(shift.getEmployeeId());
        requireCurrentShiftMonth(shift.getDate());
        requireOpenPayroll(shift.getEmployeeId(), YearMonth.from(shift.getDate()));
        changeInternal(() -> {
            if (shifts.containsKey(shift.getId())) throw new IllegalArgumentException("Mã ca đã tồn tại.");
            requireStandardShift(shift);
            putShift(shift, false);
            syncPayroll(shift.getEmployeeId(), YearMonth.from(shift.getDate()), true, now());
        });
    }
    public void deleteShifts(java.util.Collection<String> ids) {
        AccountList.require(AccountList.Permission.MANAGE_EMPLOYEES);
        changeInternal(() -> {
            java.util.Set<String> keys = new java.util.HashSet<>();
            java.util.Set<String> affected = new java.util.HashSet<>();
            for (String id : ids) {
                String key = InputHelper.id(id);
                if (!keys.add(key)) throw new IllegalArgumentException("Mã ca bị lặp trong yêu cầu xóa.");
                WorkShift shift = shifts.get(key);
                if (shift == null) throw new IllegalArgumentException("Không tìm thấy ca " + key);
                requireCurrentShiftMonth(shift.getDate());
                requireOpenPayroll(shift.getEmployeeId(), YearMonth.from(shift.getDate()));
                if (hasInvoiceForShift(shift)) throw new IllegalStateException("Ca " + key + " đã có hóa đơn; không thể xóa.");
                affected.add(shift.getEmployeeId() + "|" + YearMonth.from(shift.getDate()));
            }
            keys.forEach(shifts::remove);
            for (String entry : affected) {
                String[] parts = entry.split("\\|", -1);
                syncPayroll(parts[0], YearMonth.parse(parts[1]), true, now());
            }
        });
    }
    void restorePayroll(Payroll payroll) { putPayroll(payroll); }
    private void requireOpenPayroll(String employeeId, YearMonth month) {
        if (payrolls.values().stream().anyMatch(p -> p.getEmployeeId().equalsIgnoreCase(employeeId)
                && p.getMonth().equals(month) && p.isFinalized()))
            throw new IllegalStateException("Bảng lương tháng " + month + " của " + employeeId + " đã chốt; không thể thay đổi ca.");
    }
    private void refreshPayrolls() {
        java.util.Set<String> periods = new java.util.LinkedHashSet<>();
        for (WorkShift shift : shifts.values()) periods.add(shift.getEmployeeId() + "|" + YearMonth.from(shift.getDate()));
        for (Payroll payroll : payrolls.values()) periods.add(payroll.getEmployeeId() + "|" + payroll.getMonth());
        LocalDateTime time = now();
        for (String period : periods) {
            String[] parts = period.split("\\|", -1);
            syncPayroll(parts[0], YearMonth.parse(parts[1]), false, time);
        }
    }
    private void syncPayroll(String employeeId, YearMonth month, boolean enforceFinalized, LocalDateTime time) {
        Payroll existing = payrolls.values().stream()
                .filter(p -> p.getEmployeeId().equalsIgnoreCase(employeeId) && p.getMonth().equals(month))
                .findFirst().orElse(null);
        int count = Payroll.shiftsFor(employeeId, month, getShifts(), time);
        if (existing != null && existing.isFinalized()) {
            if (enforceFinalized && (existing.getMode() != Payroll.Mode.SHIFT || existing.getShiftCount() != count))
                throw new IllegalStateException("Bảng lương tháng " + month + " đã chốt; không thể thay đổi số ca.");
            return;
        }
        if (existing != null && existing.getMode() == Payroll.Mode.HOUR) return;
        if (existing != null && existing.getShiftCount() == count) return;
        payrolls.values().removeIf(p -> p.getEmployeeId().equalsIgnoreCase(employeeId) && p.getMonth().equals(month));
        if (count > 0) {
            String id = existing == null ? "BL-" + employeeId + "-" + month.toString().replace("-", "") : existing.getId();
            double rate = existing != null && existing.getMode() == Payroll.Mode.SHIFT
                    ? existing.getRate() : Payroll.PAY_PER_SHIFT;
            putPayroll(new Payroll(id, employeeId, month, count, rate));
        }
    }
    public void finalizePayroll(String employeeId, YearMonth month) {
        AccountList.require(AccountList.Permission.MANAGE_EMPLOYEES);
        refreshPayrolls();
        Payroll existing = payrolls.values().stream()
                .filter(p -> p.getEmployeeId().equalsIgnoreCase(employeeId) && p.getMonth().equals(month))
                .findFirst().orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bảng lương cần chốt."));
        if (existing.isFinalized()) throw new IllegalStateException("Bảng lương đã được chốt");
        changeInternal(() -> {
            Payroll current = payrolls.values().stream()
                    .filter(p -> p.getEmployeeId().equalsIgnoreCase(employeeId) && p.getMonth().equals(month))
                    .findFirst().orElseThrow(() -> new IllegalArgumentException("Không tìm thấy bảng lương cần chốt."));
            if (current.getMode() != Payroll.Mode.SHIFT) throw new IllegalStateException("Bảng lương giờ cũ không thể chốt theo ca.");
            if (current.isFinalized()) throw new IllegalStateException("Bảng lương đã được chốt");
            payrolls.put(current.getId(), current.finalized());
        });
    }
    private void putPayroll(Payroll payroll) {
        if (employees.findById(payroll.getEmployeeId()) == null) throw new IllegalArgumentException("Không tìm thấy nhân viên.");
        if (payrolls.containsKey(payroll.getId()) || payrolls.values().stream().anyMatch(p -> p.getEmployeeId().equals(payroll.getEmployeeId()) && p.getMonth().equals(payroll.getMonth())))
            throw new IllegalArgumentException("Mã bảng lương đã tồn tại hoặc nhân viên đã có bảng lương tháng này.");
        payrolls.put(payroll.getId(), payroll);
    }
    public Promotion findPromotion(String code) {
        if (code == null || code.isBlank()) return null;
        return promotions.get(Promotion.normalizeCode(code));
    }
    void restorePromotion(Promotion promotion) {
        if (promotions.putIfAbsent(promotion.getCode(), promotion) != null)
            throw new IllegalArgumentException("Mã khuyến mãi đã tồn tại.");
    }
    public void savePromotion(Promotion promotion) {
        AccountList.require(AccountList.Permission.MANAGE_ACCOUNTS);
        changeInternal(() -> promotions.put(promotion.getCode(), promotion));
    }
    public void deletePromotion(String code) {
        AccountList.require(AccountList.Permission.MANAGE_ACCOUNTS);
        changeInternal(() -> {
            if (promotions.remove(Promotion.normalizeCode(code)) == null)
                throw new IllegalArgumentException("Không tìm thấy mã khuyến mãi.");
        });
    }
    private StoreFile file;
    void useFile(StoreFile file) { this.file = file; }
    public void save() throws IOException { file.save(this); }
    public void change(Runnable command) {
        AccountList.require(AccountList.Permission.MANAGE_BOOKS);
        changeInternal(command);
    }
    public void addCustomer(Customer customer) {
        AccountList.require(AccountList.Permission.MANAGE_CUSTOMERS);
        changeInternal(() -> getCustomers().add(customer));
    }
    public void updateCustomer(Customer customer) {
        AccountList.require(AccountList.Permission.MANAGE_CUSTOMERS);
        changeInternal(() -> {
            if (!customers.updateById(customer.getId(), customer)) throw new IllegalArgumentException("Không tìm thấy khách hàng.");
        });
    }
    public void renameCustomer(String oldId, Customer replacement) {
        AccountList.require(AccountList.Permission.MANAGE_CUSTOMERS);
        changeInternal(() -> {
            if (getCustomers().findById(oldId) == null) throw new IllegalArgumentException("Không tìm thấy khách hàng.");
            if (customers.findById(replacement.getId()) != null)
                throw new IllegalArgumentException("Mã khách hàng đã tồn tại.");
            for (var invoice : getInvoices().getAll())
                if (invoice.getCustomer().getId().equalsIgnoreCase(oldId))
                    throw new IllegalStateException("Không thể đổi mã khách hàng đã phát sinh hóa đơn.");
            var people = customers.getAll().toArray(new Customer[0]);
            for (int i = 0; i < people.length; i++)
                if (people[i].getId().equalsIgnoreCase(oldId)) people[i] = replacement;
            customers.replaceAll(people);
        });
    }
    public void renameBook(String oldId, Book replacement) {
        AccountList.require(AccountList.Permission.MANAGE_BOOKS);
        changeInternal(() -> {
            requireCategory(replacement);
            if (getBooks().findById(oldId) == null) throw new IllegalArgumentException("Không tìm thấy sách.");
            if (getBooks().findById(replacement.getId()) != null)
                throw new IllegalArgumentException("Mã sách đã tồn tại.");
            for (var invoice : getInvoices().getAll())
                for (var detail : invoice.getDetails())
                    if (detail.getBookId().equalsIgnoreCase(oldId))
                        throw new IllegalStateException("Không thể đổi mã sách đã phát sinh hóa đơn.");
            for (String row : getStockEvents()) {
                String[] fields = row.split("\\|", -1);
                if (fields.length > 2 && ((fields[0].equals("SOURCE") && fields[1].equalsIgnoreCase(oldId))
                        || (!fields[0].equals("SOURCE") && fields[2].equalsIgnoreCase(oldId))))
                    throw new IllegalStateException("Không thể đổi mã sách đã có nhật ký kho/nguồn cung.");
            }
            var books = getBooks().getAll().toArray(new Book[0]);
            for (int i = 0; i < books.length; i++)
                if (books[i].getId().equalsIgnoreCase(oldId)) books[i] = replacement;
            getBooks().replaceAll(books);
        });
    }
    public void deleteCustomer(String id) {
        AccountList.require(AccountList.Permission.DELETE_CUSTOMERS);
        changeInternal(() -> {
            if (!deletePerson(id, true)) throw new IllegalArgumentException("Không tìm thấy khách hàng.");
        });
    }
    public void addCustomers(Customer[] customers) {
        AccountList.require(AccountList.Permission.MANAGE_CUSTOMERS);
        changeInternal(() -> { for (Customer customer : customers) getCustomers().add(customer); });
    }
    public void payInvoice(InvoiceList invoiceService, Invoice quote) {
        AccountList.require(AccountList.Permission.CREATE_INVOICE);
        changeInternal(() -> {
            java.util.Map<String, Integer> before = new java.util.LinkedHashMap<>();
            for (var detail : quote.getDetails()) {
                Book book = getBooks().findById(detail.getBookId());
                before.put(detail.getBookId(), book.getQuantity());
            }
            invoiceService.payInvoice(quote);
            before.forEach((id, quantity) -> addStockEvent("STOCK|" + LocalDate.now() + "|" + id + "|" + quantity + "|"
                    + getBooks().findById(id).getQuantity() + "|Bán hàng - hóa đơn " + quote.getId()));
        });
    }
    private void changeInternal(Runnable command) {
        var before = StoreFile.encode(this);
        try {
            command.run();
            save();
        } catch (IOException | RuntimeException error) {
            try { restore(StoreFile.decode(before)); }
            catch (IOException rollbackError) { throw new IllegalStateException("Không thể khôi phục phiên dữ liệu.", rollbackError); }
            throw new IllegalStateException("Thao tác thất bại, dữ liệu đã được hoàn tác: " + error.getMessage(), error);
        }
    }
    public void deleteBook(String id) {
        AccountList.require(AccountList.Permission.MANAGE_BOOKS);
        if (!books.deleteBook(id, invoices))
            throw new IllegalArgumentException("Không tìm thấy sách: " + id);
    }
    public void stock(String id, int value, boolean addition, String reason) {
        AccountList.require(AccountList.Permission.MANAGE_INVENTORY);
        if (reason == null || reason.isBlank() || reason.contains("|") || reason.contains("\n") || reason.contains("\r"))
            throw new IllegalArgumentException("Phải nhập lý do hợp lệ, không chứa dấu |.");
        Book book = getBooks().findById(id);
        if (book == null) throw new IllegalArgumentException("Không tìm thấy sách: " + id);
        int old = book.getQuantity();
        if (addition) books.restock(id, value);
        else {
            if (value > BookList.MAX_BOOK_QUANTITY)
                throw new IllegalArgumentException("Tồn kho mỗi đầu sách tối đa 10.000 quyển.");
            book.setQuantity(value);
        }
        addStockEvent("STOCK|" + LocalDate.now() + "|" + book.getId() + "|" + old + "|" + book.getQuantity() + "|" + reason.trim());
    }

    public void receiveStock(String bookId, int amount, String supplierId, String reason) {
        AccountList.require(AccountList.Permission.MANAGE_INVENTORY);
        if (reason == null || reason.isBlank() || reason.contains("|") || reason.contains("\n") || reason.contains("\r"))
            throw new IllegalArgumentException("Phải nhập lý do hợp lệ, không chứa dấu |.");
        if (amount <= 0) throw new IllegalArgumentException("Số lượng nhập phải lớn hơn 0.");
        Book book = getBooks().findById(bookId);
        if (book == null) throw new IllegalArgumentException("Không tìm thấy sách: " + bookId);
        var supplier = getSuppliers().findById(supplierId);
        if (supplier == null) throw new IllegalArgumentException("Không tìm thấy nhà cung cấp: " + supplierId);
        int old = book.getQuantity();
        if (amount > BookList.MAX_BOOK_QUANTITY - old)
            throw new IllegalArgumentException("Tồn kho mỗi đầu sách tối đa 10.000 quyển.");
        try { book.setQuantity(Math.addExact(old, amount)); }
        catch (ArithmeticException e) { throw new IllegalArgumentException("Tồn kho vượt giới hạn.", e); }
        addStockEvent("RECEIPT|" + LocalDate.now() + "|" + book.getId() + "|" + old + "|"
                + book.getQuantity() + "|" + supplier.getId() + "|" + supplier.getName() + "|" + reason.trim());
    }
    boolean deletePerson(String id, boolean customer) {
        AccountList.require(customer ? AccountList.Permission.DELETE_CUSTOMERS : AccountList.Permission.MANAGE_EMPLOYEES);
        if (id == null) return false;
        String key = id.trim();
        if (!customer && (shifts.values().stream().anyMatch(s -> s.getEmployeeId().equalsIgnoreCase(key))
                || payrolls.values().stream().anyMatch(p -> p.getEmployeeId().equalsIgnoreCase(key))))
            throw new IllegalStateException("Không thể xóa nhân viên đã có ca làm hoặc bảng lương.");
        for (Invoice invoice : invoices.getAll()) {
            if (invoice.getCustomer().getId().equalsIgnoreCase(key)
                    || invoice.getEmployee().getId().equalsIgnoreCase(key)) {
                String type = invoice.getCustomer().getId().equalsIgnoreCase(key) ? "khách hàng" : "nhân viên";
                throw new IllegalStateException("Không thể xóa " + type + " có mã " + key + " vì đã phát sinh hóa đơn.");
            }
        }
        return customer ? customers.delete(key) : employees.delete(key);
    }
    public static BookStore create() {
        return new BookStore();
    }

}
