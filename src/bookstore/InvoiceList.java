package bookstore;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class InvoiceList {
    private Invoice[] invoices;
    private int size;

    public InvoiceList() { invoices = new Invoice[4]; }

    public void replaceAll(Invoice[] values) {
        invoices = Arrays.copyOf(values, Math.max(4, values.length));
        size = values.length;
    }

    public void add(Invoice invoice) {
        if (invoice == null) throw new IllegalArgumentException("Dữ liệu không được null.");
        if (findById(invoice.getId()) != null) {
            throw new IllegalArgumentException("Mã đã tồn tại: " + invoice.getId());
        }
        if (size == invoices.length) invoices = Arrays.copyOf(invoices, invoices.length * 2);
        if (!invoice.isCompleted()) throw new IllegalStateException("Chỉ lưu hóa đơn đã thanh toán; không tự thanh toán khi thêm vào repository.");
        invoices[size++] = invoice;
    }

    public List<Invoice> getAll() {
        return new ArrayList<>(Arrays.asList(Arrays.copyOf(invoices, size)));
    }

    public Invoice findById(String id) {
        if (id == null || id.isBlank()) return null;
        id = id.trim();
        for (int i = 0; i < size; i++) {
            Invoice invoice = invoices[i];
            if (invoice.getId().equalsIgnoreCase(id)) return invoice;
        }
        return null;
    }
    private BookList books;
    private CustomerList customers;
    private EmployeeList employees;
    void bind(BookList books, CustomerList customers, EmployeeList employees) {
        this.books = books;
        this.customers = customers;
        this.employees = employees;
    }
    public Invoice createInvoice(String id, String customerId, Employee employee,
                                 Map<String, Integer> quantities) {
        AccountList.require(AccountList.Permission.CREATE_INVOICE);
        Invoice invoice = prepareInvoice(id, customerId, employee, quantities);
        return commitInvoice(invoice);
    }

    /** Return the authoritative employee only when their current position may create  */
    public Employee requireInvoiceEmployee(Employee candidate) {
        AccountList.require(AccountList.Permission.CREATE_INVOICE);
        if (candidate == null) throw new IllegalArgumentException("Chưa chọn nhân viên hợp lệ.");
        Employee current = employees.findById(candidate.getId());
        var account = AccountList.currentAccount();
        if (account != null && account.getRole() == Account.Role.EMPLOYEE
                && !account.getEmployeeId().equalsIgnoreCase(candidate.getId()))
            throw new SecurityException("Nhân viên chỉ được lập hóa đơn bằng tài khoản được liên kết với chính mình.");
        if (current == null) throw new IllegalArgumentException("Nhân viên không có trong danh sách.");
        if (account == null
                && !current.getPosition().equalsIgnoreCase("Thu ngân")
                && !current.getPosition().equalsIgnoreCase("Quản lý")) {
            throw new IllegalArgumentException("Chỉ nhân viên Thu ngân hoặc Quản lý được lập hóa đơn.");
        }
        return current;
    }

    /** Revalidate a displayed quote and reject stale prices instead of charging a different amount. */
    public Invoice payInvoice(Invoice quote) {
        AccountList.require(AccountList.Permission.CREATE_INVOICE);
        if (quote == null || quote.getStatus() != Invoice.Status.DRAFT)
            throw new IllegalArgumentException("Chỉ được thanh toán hóa đơn đang lập.");
        Map<String, Integer> quantities = new LinkedHashMap<>();
        for (InvoiceDetail d : quote.getDetails()) {
            if (quantities.putIfAbsent(d.getBookId(), d.getQuantity()) != null)
                throw new IllegalArgumentException("Trùng dòng sách trong hóa đơn.");
        }
        Invoice current = prepareInvoice(quote.getId(), quote.getCustomer().getId(), quote.getEmployee(), quantities);
        if (!current.getShiftId().equals(quote.getShiftId()))
            throw new SecurityException("Ca làm đã thay đổi hoặc kết thúc. Cần đăng nhập lại khi có ca hợp lệ.");
        for (int i = 0; i < current.getDetails().size(); i++) {
            if (Double.compare(current.getDetails().get(i).getPrice(), quote.getDetails().get(i).getPrice()) != 0)
                throw new IllegalStateException("Giá sách đã thay đổi. Vui lòng xem lại hóa đơn trước khi xác nhận.");
        }
        if (!quote.getPromotionCode().isEmpty()) {
            Promotion promotion = session.findPromotion(quote.getPromotionCode());
            if (promotion == null) throw new IllegalStateException("Mã khuyến mãi không còn tồn tại.");
            current.applyPromotion(promotion);
        }
        if (Double.compare(current.getTotal(), quote.getTotal()) != 0)
            throw new IllegalStateException("Tổng tiền đã thay đổi. Vui lòng xác nhận lại.");
        Invoice invoice = new Invoice(current.getId(), current.getCustomer(), current.getEmployee(), quote.getCreatedAt());
        invoice.setShiftId(current.getShiftId());
        for (InvoiceDetail detail : current.getDetails()) invoice.addDetail(detail);
        if (!current.getPromotionCode().isEmpty()) {
            invoice.setPromotion(current.getPromotionCode(), current.getDiscount());
        }
        return commitInvoice(invoice);
    }

    private Invoice commitInvoice(Invoice invoice) {
        Map<Book, Integer> remainingStock = new LinkedHashMap<>();
        for (InvoiceDetail detail : invoice.getDetails()) {
            Book book = books.findById(detail.getBookId());
            remainingStock.put(book, book.getQuantity() - detail.getQuantity());
        }
        invoice.complete(session == null ? java.time.LocalDateTime.now() : session.now());
        // Repository rejection occurs before stock is touched. The application wraps this
        // command in BookStore.change to commit invoice + stock + text file together.
        add(invoice);
        remainingStock.forEach(Book::setQuantity);
        return invoice;
    }

    /** Validate all current references and totals without recording sales or changing stock. */
    public Invoice prepareInvoice(String id, String customerId, Employee employee,
                                  Map<String, Integer> quantities) {
        AccountList.require(AccountList.Permission.CREATE_INVOICE);
        if (id == null || id.isBlank()) throw new IllegalArgumentException("Mã hóa đơn không được trống.");
        if (findById(id) != null) throw new IllegalArgumentException("Mã hóa đơn đã tồn tại.");
        Customer customer = customers.findById(customerId);
        if (customer == null) throw new IllegalArgumentException("Khách hàng không còn tồn tại: " + customerId);
        employee = requireInvoiceEmployee(employee);
        if (quantities == null || quantities.isEmpty()) throw new IllegalArgumentException("Giỏ hàng rỗng.");

        Map<String, Integer> cart = new LinkedHashMap<>();
        for (Map.Entry<String, Integer> entry : quantities.entrySet()) {
            String bookId = entry.getKey();
            Integer quantity = entry.getValue();
            if (bookId == null || bookId.isBlank() || quantity == null || quantity <= 0) {
                throw new IllegalArgumentException("Dòng giỏ hàng không hợp lệ.");
            }
            String normalizedId = bookId.trim().toUpperCase(Locale.ROOT);
            try {
                cart.merge(normalizedId, quantity, Math::addExact);
            } catch (ArithmeticException e) {
                throw new IllegalArgumentException("Số lượng vượt giới hạn.", e);
            }
        }

        Invoice invoice = new Invoice(id, customer, employee,
                session == null ? java.time.LocalDateTime.now() : session.now());
        Account account = AccountList.currentAccount();
        if (account != null && account.getRole() == Account.Role.EMPLOYEE) {
            if (session == null) throw new SecurityException("Chưa kết nối lịch ca để lập hóa đơn.");
            WorkShift shift = session.findWorkingShift(account.getEmployeeId(), session.now());
            if (shift == null) throw new SecurityException("Bạn chưa được phân ca vào thời điểm này. Cần đăng nhập lại khi có ca hợp lệ.");
            invoice.setShiftId(shift.getId());
        }
        for (Map.Entry<String, Integer> entry : cart.entrySet()) {
            Book book = books.findById(entry.getKey());
            if (book == null) throw new IllegalArgumentException("Không tìm thấy sách: " + entry.getKey());
            if (entry.getValue() > book.getQuantity()) {
                throw new IllegalStateException("Không đủ tồn kho: " + book.getId());
            }
            invoice.addDetail(new InvoiceDetail(book, entry.getValue()));
        }
        if (!Double.isFinite(invoice.getTotal()) || invoice.getTotal() <= 0)
            throw new IllegalArgumentException("Tổng tiền thanh toán không hợp lệ.");
        return invoice;
    }

    public Invoice[] filter(java.time.LocalDate from, java.time.LocalDate to, String customerId) {
        AccountList.require(AccountList.Permission.VIEW_OWN_INVOICES);
        if (from == null || to == null || from.isAfter(to)) throw new IllegalArgumentException("Khoảng ngày không hợp lệ.");
        var stream = getAll().stream().filter(Invoice::isCompleted);
        var account = AccountList.currentAccount();
        if (account != null && account.getRole() == Account.Role.EMPLOYEE)
            stream = stream.filter(i -> i.getEmployee().getId().equalsIgnoreCase(account.getEmployeeId()));
        return stream
                .filter(i -> !i.getCreatedDate().isBefore(from) && !i.getCreatedDate().isAfter(to))
                .filter(i -> customerId == null || i.getCustomer().getId().equalsIgnoreCase(customerId.trim()))
                .sorted(java.util.Comparator.comparing(Invoice::getCreatedDate).thenComparing(Invoice::getId))
                .toArray(Invoice[]::new);
    }
    public Invoice[] history(String customerId) {
        Invoice[] result = filter(java.time.LocalDate.MIN, java.time.LocalDate.MAX, customerId);
        java.util.Arrays.sort(result, java.util.Comparator.comparing(Invoice::getPaymentDate).thenComparing(Invoice::getCreatedAt));
        return result;
    }
    public List<Invoice> getInvoices() {
        AccountList.require(AccountList.Permission.VIEW_OWN_INVOICES);
        var account = AccountList.currentAccount();
        if (account == null || account.getRole() == Account.Role.ADMIN) return getAll();
        return getAll().stream().filter(i -> i.getEmployee().getId().equalsIgnoreCase(account.getEmployeeId())).toList();
    }
    public Invoice findInvoice(String id) {
        AccountList.require(AccountList.Permission.VIEW_OWN_INVOICES);
        Invoice invoice = findById(id);
        var account = AccountList.currentAccount();
        if (invoice != null && account != null && account.getRole() == Account.Role.EMPLOYEE
                && !invoice.getEmployee().getId().equalsIgnoreCase(account.getEmployeeId()))
            throw new SecurityException("Nhân viên chỉ được xem hóa đơn do mình lập.");
        return invoice;
    }

    private BookStore session;
    private InputHelper input;

    void bindConsole(BookStore session, InputHelper input) {
        this.session = session;
        this.input = input;
    }


    void checkout() {
        AccountList.require(AccountList.Permission.CREATE_INVOICE);
        String id = input.readNewCode("HD", "Mã hóa đơn: ");
        if (id.isBlank() || id.contains("|")) throw new IllegalArgumentException("Mã hóa đơn không hợp lệ.");
        if (this.findInvoice(id) != null) throw new IllegalArgumentException("Mã hóa đơn đã tồn tại: " + id);
        Customer customer = readCustomer();
        Employee cashier = readCashier();
        Map<String, Integer> cart = readCart();

        Invoice quote = this.prepareInvoice(id, customer.getId(), cashier, cart);
        InputHelper.invoice(quote);
        if (!confirmPayment(quote)) {
            quote.cancel();
            System.out.println("Đã hủy hóa đơn. Tồn kho và doanh thu không thay đổi.");
            return;
        }
        try {
            session.payInvoice(this, quote);
        } catch (IllegalArgumentException | IllegalStateException error) {
            throw new IllegalStateException("Thanh toán không thành công: " + error.getMessage(), error);
        }
        Invoice paid = this.findInvoice(id);
        System.out.println("THANH TOÁN THÀNH CÔNG!");
        InputHelper.invoice(paid);
        System.out.println("Tồn kho còn lại:");
        for (InvoiceDetail detail : paid.getDetails()) {
            Book remaining = books.findBook(detail.getBookId());
            System.out.println(remaining.getId() + " - " + remaining.getTitle() + ": " + remaining.getQuantity());
        }
    }

    private Customer readCustomer() {
        while (true) {
            String id = input.readExistingCode("KH", "Mã khách hàng: ");
            Customer customer = customers.findCustomer(id);
            if (customer != null) return customer;
            System.out.println("Không tìm thấy khách hàng có mã " + id + ". Vui lòng nhập lại.");
        }
    }

    private Employee readCashier() {
        Account active = AccountList.currentAccount();
        if (active != null && active.getRole() == Account.Role.EMPLOYEE) {
            Employee cashier = session.getEmployees().findById(active.getEmployeeId());
            if (cashier == null) throw new SecurityException("Tài khoản chưa liên kết nhân viên hợp lệ.");
            return cashier;
        }
        while (true) {
            String id = input.readExistingCode("NV", "Mã nhân viên: ");
            Employee candidate = session.getEmployees().findById(id);
            if (candidate == null) {
                System.out.println("Không tìm thấy nhân viên có mã " + id + ". Vui lòng nhập lại.");
                continue;
            }
            try {
                return this.requireInvoiceEmployee(candidate);
            } catch (IllegalArgumentException e) {
                System.out.println(e.getMessage() + " Vui lòng nhập mã nhân viên khác.");
            }
        }
    }

    private Map<String, Integer> readCart() {
        Map<String, Integer> cart = new LinkedHashMap<>();
        System.out.println("Danh sách sách có thể mua:");
        InputHelper.books(books.getBooks().stream().filter(book -> book.getQuantity() > 0).toArray(Book[]::new));
        while (true) {
            String bookId = input.readExistingCode("S", "Mã sách cần lập hóa đơn: ");
            Book book = books.findBook(bookId);
            if (book == null) {
                System.out.println("Không tìm thấy sách có mã " + bookId + ". Vui lòng nhập lại.");
                continue;
            }
            if (book.getQuantity() == 0) {
                System.out.println("Sách đã hết hàng. Vui lòng chọn sách khác.");
                continue;
            }
            int quantity = input.readInt("Số lượng mua: ");
            if (quantity <= 0) {
                System.out.println("Số lượng phải lớn hơn 0.");
                continue;
            }
            long combinedQuantity = (long) cart.getOrDefault(book.getId(), 0) + quantity;
            if (combinedQuantity > book.getQuantity()) {
                System.out.println("Không đủ tồn kho cho tổng số lượng. Tồn hiện tại: " + book.getQuantity());
                continue;
            }
            cart.put(book.getId(), (int) combinedQuantity);
            printCart(cart);
            while (true) {
                String more = input.read("Có mua thêm sách không? (C/K): ");
                if (more.equalsIgnoreCase("C")) break;
                if (more.equalsIgnoreCase("K")) return cart;
                System.out.println("Vui lòng nhập C để thêm sách hoặc K để hoàn tất hóa đơn.");
            }
        }
    }

    private boolean confirmPayment(Invoice quote) {
        var available = session.getPromotions().stream()
                .filter(p -> p.isEffective(quote.getCreatedDate())).toList();
        System.out.println("Khuyến mãi đang hiệu lực:");
        for (int i = 0; i < available.size(); i++) {
            Promotion promotion = available.get(i);
            System.out.printf("%d. %s - %s: giảm %d%% (tối đa 10.000 VNĐ), đơn từ %,d VNĐ%n",
                    i + 1, promotion.getCode(), promotion.getName(), promotion.getPercent(), promotion.getMinimumSubtotal());
        }
        System.out.println("0. Không áp dụng khuyến mãi");
        while (true) {
            int choice = input.readInt("Chọn số khuyến mãi: ");
            if (choice == 0) break;
            if (choice < 0 || choice > available.size()) { System.out.println("Lựa chọn không hợp lệ."); continue; }
            try {
                quote.applyPromotion(available.get(choice - 1));
                InputHelper.invoice(quote);
                break;
            } catch (IllegalArgumentException error) {
                System.out.println(error.getMessage());
            }
        }
        while (true) {
            String answer = input.read("Nhập OK để đồng ý thanh toán hoặc HỦY để hủy hóa đơn: ");
            if (answer.equalsIgnoreCase("OK")) return true;
            if (answer.equalsIgnoreCase("HUY") || answer.equalsIgnoreCase("HỦY")) return false;
            System.out.println("Vui lòng nhập OK hoặc HỦY.");
        }
    }

    private void printCart(Map<String, Integer> cart) {
        System.out.printf("%-10s %-28s %8s %12s %14s%n", "Mã sách", "Tên sách", "Số lượng", "Đơn giá", "Thành tiền");
        double total = 0;
        for (var entry : cart.entrySet()) {
            Book book = books.findBook(entry.getKey());
            double amount = book.getPrice() * entry.getValue();
            total += amount;
            System.out.printf("%-10s %-28s %8d %12.0f %14.0f%n", book.getId(), book.getTitle(), entry.getValue(), book.getPrice(), amount);
        }
        System.out.printf("Tổng tiền tạm tính / phải thanh toán: %,.0f VNĐ%n", total);
    }

    void listInvoices() {
        showResults(this.filter(LocalDate.MIN, LocalDate.MAX, null));
    }

    void showInvoiceById() {
        Invoice invoice = findInvoiceForMenu();
        if (invoice != null) showResults(new Invoice[] { invoice });
    }

    void showCustomerInvoices() {
        String customerId = findCustomerIdForHistory();
        if (customerId != null) showResults(this.history(customerId));
    }

    void filterInvoices(int dateMode) {
        LocalDate[] range = InputHelper.range(input, dateMode);
        showResults(this.filter(range[0], range[1], null));
    }

    private void showResults(Invoice[] result) {
        if (result.length == 0) System.out.println("Không có hóa đơn phù hợp.");
        for (Invoice invoice : result) InputHelper.invoice(invoice);
        System.out.println(result.length == 0 ? "Tìm/lọc hóa đơn không có kết quả."
                : "Tìm/lọc hóa đơn thành công. Số hóa đơn: " + result.length);
    }

    private Invoice findInvoiceForMenu() {
        while (true) {
            String id = input.readExistingCode("HD", "Mã hóa đơn (0 để quay lại): ", "0");
            if (id.equals("0")) return null;
            Invoice invoice = this.findInvoice(id);
            if (invoice != null) return invoice;
            System.out.println("Sai mã hóa đơn: " + id + ". Vui lòng nhập lại.");
        }
    }
    private String findCustomerIdForHistory() {
        while (true) {
            String id = input.readExistingCode("KH", "Mã khách hàng (0 để quay lại): ", "0");
            if (id.equals("0")) return null;
            if (customers.findCustomer(id) != null) return id;
            System.out.println("Sai mã khách hàng: " + id + ". Vui lòng nhập lại.");
        }
    }

    void showOwnInvoices() {
        for (Invoice invoice : this.getInvoices()) printInvoice(invoice);
        if (this.getInvoices().isEmpty()) System.out.println("Bạn chưa lập hóa đơn nào.");
    }

    private void printInvoice(Invoice invoice) {
        System.out.println("\n============== HÓA ĐƠN ==============");
        System.out.println("Mã HĐ: " + invoice.getId());
        System.out.println("Khách hàng: " + invoice.getCustomerName());
        System.out.println("Nhân viên: " + invoice.getEmployeeName());
        System.out.println("--------------------------------------");

        System.out.println("Ngày lập: " + invoice.getCreatedDate());
        if (!invoice.getShiftId().isBlank()) System.out.println("Mã ca: " + invoice.getShiftId());
        for (InvoiceDetail d : invoice.getDetails()) {
            System.out.printf("%-25s x%-3d %10.0f%n",
                    d.getBookTitle(), d.getQuantity(), d.getAmount());
        }

        System.out.println("--------------------------------------");
        if (!invoice.getPromotionCode().isEmpty())
            System.out.printf("Khuyến mãi %s: -%,.0f VNĐ%n", invoice.getPromotionCode(), invoice.getDiscount());
        System.out.printf("TỔNG TIỀN: %,.0f VNĐ%n", invoice.getTotal());
        System.out.println("======================================");
    }
}
