package bookstore;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.NoSuchElementException;
import java.util.Scanner;

public final class Main {
    private final InputHelper input;
    private final BookStore store;
    private final BookList books;
    private final CustomerList customers;
    private final EmployeeList employees;
    private final SupplierList suppliers;
    private final InvoiceList invoices;
    private final InventoryReport inventory;
    private final SalesReport sales;
    private final AccountList accounts;

    private Main(BookStore store, InputHelper input, StoreFile accountFile) throws IOException {
        this.input = input;
        this.store = store;
        accounts = accountFile.exists() ? accountFile.loadAccounts() : new AccountList();
        accounts.configure(accountFile, store.getEmployees(), store);
        accounts.bindConsole(input);
        AccountList.enable(accounts);
        books = store.getBooks();
        books.bindConsole(store, input);
        customers = store.getCustomers();
        customers.bindConsole(store, input);
        employees = store.getEmployees();
        employees.bindConsole(store, input, accounts);
        suppliers = store.getSuppliers();
        suppliers.bindConsole(store, input);
        invoices = store.getInvoices();
        invoices.bindConsole(store, input);
        inventory = new InventoryReport(store, input);
        sales = new SalesReport(input, store);
    }

    public static void main(String[] args) {
        InputHelper.configureConsole();
        try (Scanner scanner = new Scanner(System.in, StandardCharsets.UTF_8)) {
            int exitCode = runInteractive(args, scanner);
            if (exitCode != 0) System.exit(exitCode);
        }
    }

    /** The caller owns the Scanner. */
    public static int run(String[] args, Scanner scanner) {
        return runInteractive(args, scanner);
    }

    public static int runInteractive(String[] args, Scanner scanner) {
        try {
            Path path = StoreFile.resolveStoreFile(args);
            StoreFile storeFile = new StoreFile(path);
            BookStore store = storeFile.openOrCreate();
            System.out.println("Dữ liệu: " + path.toAbsolutePath());
            Main app = new Main(store, new InputHelper(scanner), new StoreFile(StoreFile.resolveAccountFile(path)));
            app.accounts.bootstrapAdmin();
            try {
                app.showLoginMenu();
            } catch (NoSuchElementException e) {
                System.out.println("Đã kết thúc nhập liệu; đang lưu dữ liệu đã hoàn tất.");
                store.save();
            }
            return 0;
        } catch (IOException | IllegalArgumentException e) {
            System.err.println("Không thể mở/lưu dữ liệu: " + e.getMessage());
            System.err.println("Không tự tạo mẫu đè lên file lỗi. Kiểm tra file hoặc dùng --data <file-khác.txt>.");
            return 1;
        }
    }

    private void showLoginMenu() {
        while (true) {
            System.out.println("\n========== BOOKSTORE MANAGEMENT ==========");
            try {
                String username = input.read("Tên đăng nhập (0 để thoát): ");
                if (username.equals("0")) {
                    store.save();
                    return;
                }
                Account account = accounts.login(username);
                if (accounts.isAuthenticated()) {
                    if (account.getRole() == Account.Role.ADMIN) showAdminMenu();
                    else showEmployeeMenu();
                    store.save();
                }
                accounts.logoutFromMenu();
            } catch (IllegalArgumentException | IllegalStateException | IOException e) {
                System.out.println("Không thể hoàn tất: " + e.getMessage());
            }
        }
    }

    private void showAdminMenu() throws IOException {
        while (accounts.isAuthenticated()) {
            InputHelper.options("ADMIN MENU", "Quản lý sách", "Quản lý nhà cung cấp", "Quản lý tồn kho",
                    "Quản lý khách hàng", "Quản lý khuyến mãi", "Lập hóa đơn", "Quản lý hóa đơn",
                    "Báo cáo doanh thu", "Quản lý nhân viên", "Ca làm và bảng lương",
                    "Quản lý tài khoản", "Đổi mật khẩu", "Lưu dữ liệu");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { store.save(); return; }
                    case 1 -> showBookMenu();
                    case 2 -> showSupplierMenu();
                    case 3 -> showInventoryMenu();
                    case 4 -> showCustomerMenu();
                    case 5 -> showPromotionMenu();
                    case 6 -> invoices.checkout();
                    case 7 -> showInvoiceMenu();
                    case 8 -> showSalesMenu();
                    case 9 -> showEmployeeManagementMenu();
                    case 10 -> showWorkMenu();
                    case 11 -> showAccountMenu();
                    case 12 -> accounts.changePassword();
                    case 13 -> {
                        store.save();
                        System.out.println("Đã lưu dữ liệu.");
                    }
                    default -> invalidChoice();
                }
            } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException e) {
                System.out.println("Không thể hoàn tất thao tác: " + e.getMessage());
            }
        }
    }

    private void showEmployeeMenu() throws IOException {
        while (accounts.isAuthenticated()) {
            InputHelper.options("EMPLOYEE MENU", "Xem và tìm kiếm sách", "Quản lý khách hàng",
                    "Lập hóa đơn", "Xem hóa đơn của tôi", "Xem tồn kho", "Đổi mật khẩu", "Ca làm và bảng lương của tôi");
            int choice = input.readInt("Chọn: ");
            try {
                if (choice == 1 || choice == 2 || choice == 3 || choice == 5)
                    store.requireWorkingShift(AccountList.currentAccount().getEmployeeId(), store.now());
                switch (choice) {
                    case 0 -> { store.save(); return; }
                    case 1 -> showBookMenuForEmployee();
                    case 2 -> showCustomerMenuForEmployee();
                    case 3 -> invoices.checkout();
                    case 4 -> invoices.showOwnInvoices();
                    case 5 -> inventory.showForEmployee();
                    case 6 -> accounts.changePassword();
                    case 7 -> showOwnWork();
                    default -> invalidChoice();
                }
            } catch (IOException | IllegalArgumentException | IllegalStateException | SecurityException e) {
                System.out.println("Không thể hoàn tất thao tác: " + e.getMessage());
            }
        }
    }

    private void showBookMenu() {
        while (true) {
            InputHelper.options("QUẢN LÝ SÁCH", "Thêm sách", "Hiển thị danh sách", "Tìm theo mã",
                    "Tìm theo tên hoặc từ khóa", "Sửa thông tin", "Xóa sách",
                    "Lọc theo khoảng giá", "Xem tồn kho", "Thêm nhiều sách", "Quản lý thể loại");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1 -> books.addBook();
                    case 2, 8 -> books.listBooksWithStock();
                    case 3 -> books.findBookForAdmin();
                    case 4 -> books.searchBooks();
                    case 5 -> showBookEditMenu();
                    case 6 -> books.deleteBook();
                    case 7 -> books.filterPriceInteractive();
                    case 9 -> books.addBooks();
                    case 10 -> showCategoryMenu();
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void showBookEditMenu() {
        Book current = books.selectBookForUpdate();
        InputHelper.options("SỬA THÔNG TIN SÁCH - CHỌN THÔNG TIN MUỐN SỬA",
                "Tên sách", "Tác giả", "Thể loại", "Giá nhập", "Giá bán", "Mã sách");
        int field = input.readInt("Chọn thông tin cần sửa: ");
        books.updateBook(current, field);
    }

    private void showBookMenuForEmployee() {
        while (true) {
            InputHelper.options("SÁCH", "Danh sách", "Tìm theo mã", "Tìm theo tên hoặc từ khóa", "Lọc theo giá", "Sắp xếp");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1 -> books.showBooks();
                    case 2 -> books.findBook();
                    case 3 -> books.searchBooks();
                    case 4 -> books.filterPriceInteractive();
                    case 5 -> books.sortBooks();
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void showCustomerMenu() {
        while (true) {
            InputHelper.options("QUẢN LÝ KHÁCH HÀNG", "Thêm khách hàng", "Hiển thị danh sách", "Tìm theo mã",
                    "Tìm theo tên hoặc từ khóa", "Tìm theo số điện thoại", "Sửa thông tin", "Xóa khách hàng",
                    "Lịch sử mua hàng", "Tổng số hóa đơn", "Tổng chi tiêu", "Lần mua gần nhất",
                    "Thống kê theo tổng chi tiêu", "Thêm nhiều khách hàng");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1 -> customers.addCustomer(true);
                    case 2 -> customers.showCustomers();
                    case 3 -> customers.findCustomer();
                    case 4 -> customers.findCustomersByNameOrPhone(false);
                    case 5 -> customers.findCustomersByNameOrPhone(true);
                    case 6 -> showCustomerEditMenu(true);
                    case 7 -> customers.deleteCustomer();
                    case 8, 9, 10, 11 -> customers.history(choice);
                    case 12 -> customers.rankCustomersBySpending();
                    case 13 -> customers.addCustomers();
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void showCustomerEditMenu(boolean printSuccess) {
        Customer current = customers.selectCustomerForUpdate();
        InputHelper.options("SỬA KHÁCH HÀNG - CHỌN THÔNG TIN MUỐN SỬA",
                "Họ tên", "Số điện thoại", "Mã khách hàng");
        int field = input.readInt("Chọn thông tin cần sửa: ");
        customers.updateCustomer(current, field, printSuccess);
    }

    private void showCustomerMenuForEmployee() {
        while (true) {
            InputHelper.options("KHÁCH HÀNG", "Danh sách", "Tìm theo mã", "Tìm theo tên", "Thêm khách hàng", "Cập nhật khách hàng");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1 -> customers.showCustomers();
                    case 2 -> customers.findCustomer();
                    case 3 -> customers.findByName();
                    case 4 -> customers.addCustomer(false);
                    case 5 -> showCustomerEditMenu(false);
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void showEmployeeManagementMenu() {
        while (true) {
            InputHelper.options("QUẢN LÝ NHÂN VIÊN", "Thêm nhân viên", "Hiển thị danh sách", "Tìm theo mã",
                    "Tìm theo tên", "Tìm theo điện thoại", "Tìm theo chức vụ", "Sửa thông tin", "Xóa nhân viên",
                    "Thống kê theo chức vụ", "Thêm nhiều nhân viên");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1 -> employees.addEmployee();
                    case 2 -> employees.listEmployees();
                    case 3 -> employees.findEmployee();
                    case 4, 5, 6 -> employees.searchEmployees(choice);
                    case 7 -> employees.updateEmployee();
                    case 8 -> employees.deleteEmployee();
                    case 9 -> employees.countByPosition();
                    case 10 -> employees.addEmployees();
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException | IOException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void showSupplierMenu() {
        while (true) {
            InputHelper.options("QUẢN LÝ NHÀ CUNG CẤP", "Danh sách nhà cung cấp", "Thêm nhà cung cấp",
                    "Sửa nhà cung cấp", "Xóa nhà cung cấp");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1 -> suppliers.listSuppliers();
                    case 2 -> suppliers.addSupplier();
                    case 3 -> suppliers.updateSupplier();
                    case 4 -> suppliers.deleteSupplier();
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void showInvoiceMenu() {
        AccountList.require(AccountList.Permission.VIEW_ALL_INVOICES);
        while (true) {
            InputHelper.options("QUẢN LÝ HÓA ĐƠN", "Xem tất cả", "Tìm theo mã hóa đơn", "Tìm theo mã khách hàng",
                    "Xem chi tiết hóa đơn", "Lọc theo ngày", "Lọc theo tháng", "Lọc theo năm", "Lọc theo khoảng thời gian",
                    "Sắp xếp theo ngày lập", "In hóa đơn theo mã");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1, 9 -> invoices.listInvoices();
                    case 2, 4, 10 -> invoices.showInvoiceById();
                    case 3 -> invoices.showCustomerInvoices();
                    case 5, 6, 7, 8 -> invoices.filterInvoices(choice - 3);
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException | DateTimeException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void showInventoryMenu() {
        while (true) {
            InputHelper.options("QUẢN LÝ TỒN KHO (ngưỡng cảnh báo: " + store.getLowStockThreshold() + ")",
                    "Xem toàn bộ tồn kho", "Tìm theo mã", "Tìm theo tên", "Nhập hàng từ nhà cung cấp",
                    "Điều chỉnh tồn kho (có lý do)", "Sách sắp hết hàng", "Sách đã hết hàng", "Giá trị tồn kho",
                    "Đổi ngưỡng cảnh báo");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1 -> inventory.showStock();
                    case 2 -> inventory.findStockById();
                    case 3 -> inventory.findStockByName();
                    case 4 -> inventory.receiveStock();
                    case 5 -> inventory.adjustStock();
                    case 6 -> inventory.showLowStock();
                    case 7 -> inventory.showOutOfStock();
                    case 8 -> inventory.showStockValue();
                    case 9 -> inventory.updateThreshold();
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void showSalesMenu() {
        while (true) {
            InputHelper.options("THỐNG KÊ DOANH THU", "Doanh thu hôm nay", "Doanh thu theo ngày", "Doanh thu theo tháng",
                    "Doanh thu theo năm", "Doanh thu theo khoảng thời gian", "Số lượng sách bán ra", "Doanh thu từng sách",
                    "Top sách bán chạy", "Thống kê hóa đơn", "Doanh thu theo khách hàng", "Xếp hạng nhà cung cấp theo sách bán");
            int choice = input.readInt("Chọn: ");
            if (choice == 0) return;
            if (choice < 1 || choice > 11) {
                invalidChoice();
                continue;
            }
            try {
                sales.showReport(choice);
            } catch (IllegalArgumentException | IllegalStateException | DateTimeException e) {
                System.out.println(e.getMessage());
            }
        }
    }

    private void showAccountMenu() {
        AccountList.require(AccountList.Permission.MANAGE_ACCOUNTS);
        while (true) {
            InputHelper.options("QUẢN LÝ TÀI KHOẢN", "Danh sách tài khoản", "Tạo tài khoản nhân viên",
                    "Khóa tài khoản", "Mở khóa tài khoản", "Đặt lại mật khẩu nhân viên", "Sửa tên đăng nhập/vai trò",
                    "Tìm tài khoản theo mã hoặc tên đăng nhập");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1 -> accounts.listAccounts();
                    case 2 -> accounts.createEmployeeAccount();
                    case 3 -> accounts.lockAccount();
                    case 4 -> accounts.unlockAccount();
                    case 5 -> accounts.resetEmployeePassword();
                    case 6 -> accounts.updateAccount();
                    case 7 -> accounts.findAccount();
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException | IOException e) {
                System.out.println("Không thể hoàn tất: " + e.getMessage());
            }
        }
    }

    private void showPromotionMenu() {
        AccountList.require(AccountList.Permission.MANAGE_ACCOUNTS);
        while (true) {
            InputHelper.options("QUẢN LÝ KHUYẾN MÃI", "Danh sách", "Thêm", "Sửa", "Xóa");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1 -> {
                        for (Promotion promotion : store.getPromotions())
                            System.out.printf("%s | %s | Giảm %d%% (tối đa 10.000 VNĐ) | Đơn từ %,d VNĐ | %s đến %s | %s%n",
                                    promotion.getCode(), promotion.getName(), promotion.getPercent(), promotion.getMinimumSubtotal(),
                                    promotion.getStartsOn(), promotion.getValidThrough(), promotion.isActive() ? "Hoạt động" : "Ngừng");
                        if (store.getPromotions().isEmpty()) System.out.println("Chưa có khuyến mãi.");
                    }
                    case 2, 3 -> {
                        String code;
                        while (true) {
                            try {
                                code = Promotion.normalizeCode(input.read("Mã khuyến mãi: "));
                                Promotion existing = store.findPromotion(code);
                                if (choice == 2 && existing != null) throw new IllegalArgumentException("Mã khuyến mãi đã tồn tại.");
                                if (choice == 3 && existing == null) throw new IllegalArgumentException("Không tìm thấy mã khuyến mãi.");
                                break;
                            } catch (IllegalArgumentException error) { System.out.println(error.getMessage() + " Vui lòng nhập lại."); }
                        }
                        int percent;
                        do {
                            percent = input.readInt("Phần trăm giảm (1-99): ");
                            if (percent < 1 || percent > 99) System.out.println("Mức giảm phải từ 1 đến 99%. Vui lòng nhập lại.");
                        } while (percent < 1 || percent > 99);
                        double minimum;
                        while (true) {
                            minimum = input.readDouble("Giá trị đơn hàng tối thiểu (VNĐ): ");
                            if (minimum >= 0 && minimum == Math.rint(minimum) && minimum <= Long.MAX_VALUE) break;
                            System.out.println("Giá trị tối thiểu phải là số nguyên không âm. Vui lòng nhập lại.");
                        }
                        String name;
                        while (true) {
                            try { name = InputHelper.text(input.read("Tên khuyến mãi: "), "Tên khuyến mãi"); break; }
                            catch (IllegalArgumentException error) { System.out.println(error.getMessage() + " Vui lòng nhập lại."); }
                        }
                        LocalDate starts = input.readDate("Ngày bắt đầu (dd/MM/yyyy): ");
                        LocalDate ends;
                        do {
                            ends = input.readDate("Hạn dùng (dd/MM/yyyy): ");
                            if (ends.isBefore(starts)) System.out.println("Hạn dùng phải từ ngày bắt đầu trở đi. Vui lòng nhập lại.");
                        } while (ends.isBefore(starts));
                        boolean active;
                        while (true) {
                            String answer = input.read("Đang hoạt động? (C/K): ");
                            if (answer.equalsIgnoreCase("C") || answer.equalsIgnoreCase("K")) {
                                active = answer.equalsIgnoreCase("C"); break;
                            }
                            System.out.println("Vui lòng nhập C hoặc K.");
                        }
                        store.savePromotion(new Promotion(code, name, percent, (long) minimum, starts, ends, active));
                        System.out.println("Đã lưu khuyến mãi.");
                    }
                    case 4 -> {
                        store.deletePromotion(input.read("Mã khuyến mãi cần xóa: "));
                        System.out.println("Đã xóa khuyến mãi.");
                    }
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException error) {
                System.out.println(error.getMessage());
            }
        }
    }

    private void showCategoryMenu() {
        AccountList.require(AccountList.Permission.MANAGE_BOOKS);
        while (true) {
            InputHelper.options("QUẢN LÝ THỂ LOẠI", "Thêm", "Sửa tên", "Xóa", "Danh sách");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1 -> {
                        String name = input.read("Tên thể loại: ");
                        store.addCategory(name);
                        System.out.println("Thêm thể loại '" + name.trim() + "' thành công.");
                    }
                    case 2, 3 -> {
                        var categories = store.getCategories();
                        for (int i = 0; i < categories.size(); i++) System.out.println((i + 1) + ". " + categories.get(i));
                        int index = input.readInt("Chọn số thể loại: ") - 1;
                        if (index < 0 || index >= categories.size()) throw new IllegalArgumentException("Lựa chọn không hợp lệ.");
                        String oldName = categories.get(index);
                        if (choice == 2) {
                            String newName = input.read("Tên mới: ");
                            store.renameCategory(oldName, newName);
                            System.out.println("Sửa thể loại '" + oldName + "' thành '" + newName.trim() + "' thành công.");
                        } else {
                            store.deleteCategory(oldName);
                            System.out.println("Xóa thể loại '" + oldName + "' thành công.");
                        }
                    }
                    case 4 -> {
                        var categories = store.getCategories();
                        for (int i = 0; i < categories.size(); i++) System.out.println((i + 1) + ". " + categories.get(i));
                        if (categories.isEmpty()) System.out.println("Chưa có thể loại.");
                    }
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException error) {
                String action = switch (choice) {
                    case 1 -> "Thêm";
                    case 2 -> "Sửa";
                    case 3 -> "Xóa";
                    default -> "Thao tác với";
                };
                System.out.println(action + " thể loại thất bại: " + error.getMessage());
            }
        }
    }

    private Employee selectShiftEmployee() {
        var people = employees.getAll();
        System.out.println("Danh sách toàn bộ nhân viên:");
        for (int i = 0; i < people.size(); i++) {
            Employee person = people.get(i);
            String problem = AccountList.shiftAccountProblem(person.getId());
            System.out.println((i + 1) + ". " + person + (problem == null ? " [Có thể phân ca]" : " [Không thể phân ca: " + problem + "]"));
        }
        if (people.isEmpty()) System.out.println("Chưa có hồ sơ nhân viên.");
        while (true) {
            String selection = input.read("Chọn số thứ tự, mã nhân viên hoặc username (0 để quay lại): ");
            if (selection.equals("0")) return null;
            Employee employee = null;
            if (selection.matches("[0-9]+")) {
                try {
                    int index = Integer.parseInt(selection) - 1;
                    if (index >= 0 && index < people.size()) employee = people.get(index);
                } catch (NumberFormatException ignored) { /* Report invalid choice below. */ }
                if (employee == null) { System.out.println("Số thứ tự không hợp lệ. Vui lòng chọn lại."); continue; }
            } else {
                employee = employees.findById(selection);
                if (employee == null) {
                    Account account = accounts.findByUsername(selection);
                    if (account == null) account = accounts.findById(selection);
                    if (account == null) { System.out.println("Không tìm thấy nhân viên hoặc tài khoản '" + selection + "'."); continue; }
                    if (account.getRole() != Account.Role.EMPLOYEE) {
                        System.out.println("Tài khoản '" + account.getUsername() + "' có quyền Admin, không được phân ca."); continue;
                    }
                    if (!account.isActive()) {
                        System.out.println("Tài khoản '" + account.getUsername() + "' đã bị khóa. Hãy mở khóa trước khi phân ca."); continue;
                    }
                    employee = employees.findById(account.getEmployeeId());
                    if (employee == null) {
                        System.out.println("Tài khoản '" + account.getUsername() + "' thiếu hồ sơ nhân viên " + account.getEmployeeId() + "."); continue;
                    }
                }
            }
            String problem = AccountList.shiftAccountProblem(employee.getId());
            if (problem != null) { System.out.println(problem); continue; }
            System.out.printf("Đã chọn: %s - %s.%n", employee.getId(), employee.getName());
            while (true) {
                String answer = input.read("Xác nhận phân ca cho nhân viên này? (C/K): ");
                if (answer.equalsIgnoreCase("C")) return employee;
                if (answer.equalsIgnoreCase("K")) return null;
                System.out.println("Vui lòng nhập C hoặc K.");
            }
        }
    }
    private void printShiftList(String employeeId, YearMonth month) {
        var shifts = store.getShifts().stream()
                .filter(s -> (employeeId == null || s.getEmployeeId().equalsIgnoreCase(employeeId))
                        && (month == null || YearMonth.from(s.getDate()).equals(month)))
                .sorted(java.util.Comparator.comparing(WorkShift::getDate).thenComparing(WorkShift::getStart))
                .toList();
        System.out.println("\n=== DANH SÁCH CA LÀM ===");
        if (month != null) System.out.printf("Tháng: %02d/%04d%n", month.getMonthValue(), month.getYear());
        if (shifts.isEmpty()) { System.out.println("Không có ca làm phù hợp."); return; }
        System.out.printf("%-15s %-10s %-18s %-30s %s%n", "Mã ca", "Ngày", "Khung giờ", "Nhân viên", "Trạng thái");
        System.out.println("-".repeat(92));
        for (WorkShift shift : shifts) {
            Employee employee = employees.findById(shift.getEmployeeId());
            String name = employee == null ? "Không còn hồ sơ" : employee.getName();
            if (name.length() > 22) name = name.substring(0, 21) + "…";
            String status = switch (shift.statusAt(store.now())) {
                case SCHEDULED -> "Đã phân";
                case COMPLETED -> "Hoàn thành";
                case CANCELLED -> "Đã hủy";
            };
            System.out.printf("%-15s %-10s %-18s %-30s %s%n", shift.getId(), shift.getDate().format(InputHelper.DATE),
                    shift.getStart() + "–" + shift.getEnd(), shift.getEmployeeId() + " - " + name, status);
        }
        System.out.println("Tổng cộng: " + shifts.size() + " ca.");
    }
    private void printWork(String employeeId, YearMonth month) {
        printShiftList(employeeId, month);
        var payrolls = store.getPayrolls().stream()
                .filter(p -> (employeeId == null || p.getEmployeeId().equalsIgnoreCase(employeeId))
                        && (month == null || p.getMonth().equals(month))).toList();
        if (payrolls.isEmpty()) System.out.println("Chưa có bảng lương phù hợp.");
        else payrolls.forEach(this::printPayroll);
    }
    private String money(double amount) {
        return java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag("vi-VN")).format(amount);
    }
    private void printPayroll(Payroll payroll) {
        Employee employee = employees.findById(payroll.getEmployeeId());
        String name = employee == null ? "Không còn hồ sơ" : employee.getName();
        System.out.println("\n============================================================");
        System.out.printf("BẢNG LƯƠNG THÁNG %02d/%04d%n", payroll.getMonth().getMonthValue(), payroll.getMonth().getYear());
        System.out.println("============================================================");
        System.out.println("Mã bảng lương : " + payroll.getId());
        System.out.println("Nhân viên      : " + payroll.getEmployeeId() + " - " + name);
        System.out.println("Trạng thái     : " + (payroll.isFinalized() ? "Đã chốt" : "Tạm tính"));
        System.out.println("------------------------------------------------------------");
        if (payroll.getMode() == Payroll.Mode.SHIFT) {
            System.out.println("Số ca tính lương: " + payroll.getShiftCount() + " ca");
            System.out.println("Đơn giá        : " + money(payroll.getRate()) + " đồng/ca");
            System.out.println("Cách tính      : " + payroll.getShiftCount() + " ca × " + money(payroll.getRate())
                    + " đồng/ca = " + money(payroll.getTotal()) + " đồng");
        } else {
            System.out.println("Số giờ tính lương: " + payroll.getQuantity() + " giờ (dữ liệu cũ)");
            System.out.println("Đơn giá         : " + money(payroll.getRate()) + " đồng/giờ");
            System.out.println("Phụ cấp         : " + money(payroll.getAllowance()) + " đồng");
            System.out.println("Khấu trừ        : " + money(payroll.getDeduction()) + " đồng");
        }
        System.out.println("TỔNG LƯƠNG    : " + money(payroll.getTotal()) + " đồng");
        System.out.println("============================================================");
    }
    private YearMonth parseWorkMonth(String value) {
        if (value.matches("(0?[1-9]|1[0-2])/[0-9]{4}")) {
            String[] parts = value.split("/");
            return YearMonth.of(Integer.parseInt(parts[1]), Integer.parseInt(parts[0]));
        }
        return YearMonth.parse(value);
    }
    private YearMonth readWorkMonth() {
        while (true) {
            String value = input.read("Tháng cần xem (MM/yyyy hoặc yyyy-MM, Enter để xem tất cả): ");
            if (value.isBlank()) return null;
            try { return parseWorkMonth(value); }
            catch (DateTimeException | NumberFormatException error) { System.out.println("Tháng không hợp lệ. Vui lòng nhập lại."); }
        }
    }
    private void showAllWork() {
        String key = input.read("mã nhân viên (Enter để xem tất cả): ");
        String employeeId = null;
        if (!key.isBlank()) {
            Account account = accounts.findByUsername(key);
            if (account != null) employeeId = account.getEmployeeId();
            else {
                Employee employee = employees.findById(key);
                if (employee != null) employeeId = employee.getId();
            }
            if (employeeId == null || employeeId.isBlank()) throw new IllegalArgumentException("Không tìm thấy nhân viên liên kết với '" + key + "'.");
        }
        printShiftList(employeeId, readWorkMonth());
    }
    private void showOwnWork() {
        AccountList.require(AccountList.Permission.VIEW_OWN_INVOICES);
        Account account = AccountList.currentAccount();
        if (account.getRole() != Account.Role.EMPLOYEE || employees.findById(account.getEmployeeId()) == null)
            throw new SecurityException("Tài khoản không liên kết nhân viên.");
        printWork(account.getEmployeeId(), readWorkMonth());
    }
    private void showWorkMenu() {
        AccountList.require(AccountList.Permission.MANAGE_EMPLOYEES);
        while (true) {
            InputHelper.options("CA LÀM VÀ BẢNG LƯƠNG", "Xem lịch tuần", "Thêm ca", "Sửa ca",
                    "Xóa ca", "Xem danh sách ca làm", "Xem bảng lương tháng của nhân viên");
            int choice = input.readInt("Chọn: ");
            try {
                switch (choice) {
                    case 0 -> { return; }
                    case 1 -> showWeeklySchedule();
                    case 2 -> createShift();
                    case 3 -> editShift();
                    case 4 -> deleteShift();
                    case 5 -> showAllWork();
                    case 6 -> showPayrollByEmployeeMonth();
                    default -> invalidChoice();
                }
            } catch (IllegalArgumentException | IllegalStateException | DateTimeException error) { System.out.println(error.getMessage()); }
        }
    }

    private LocalDate readWeekStart() {
        var format = java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu")
                .withResolverStyle(java.time.format.ResolverStyle.STRICT);
        while (true) {
            String value = input.read("Ngày bất kỳ trong tuần (dd/MM/yyyy, 0 để hủy): ");
            if (value.equals("0")) return null;
            try { return LocalDate.parse(value, format).with(java.time.DayOfWeek.MONDAY); }
            catch (DateTimeException error) { System.out.println("Ngày không hợp lệ. Vui lòng nhập lại."); }
        }
    }
    private LocalDate readWorkDay(LocalDate monday) {
        for (int day = 0; day < 7; day++)
            System.out.printf("%d. %s (%s)%n", day + 1, weekdayName(day), monday.plusDays(day).format(InputHelper.DATE));
        while (true) {
            int choice = input.readInt("Chọn ngày trong tuần (1–7, 0 để hủy): ");
            if (choice == 0) return null;
            if (choice >= 1 && choice <= 7) return monday.plusDays(choice - 1);
            System.out.println("Ngày chọn không hợp lệ. Vui lòng nhập lại.");
        }
    }
    private String weekdayName(int day) {
        return new String[] { "Thứ Hai", "Thứ Ba", "Thứ Tư", "Thứ Năm", "Thứ Sáu", "Thứ Bảy", "Chủ nhật" }[day];
    }
    private WorkShift.Slot readShiftSlot() {
        while (true) {
            System.out.println("1. Ca sáng 08:00–14:00\n2. Ca chiều 14:00–20:00\n0. Hủy");
            int choice = input.readInt("Chọn ca: ");
            if (choice == 0) return null;
            if (choice == 1) return WorkShift.Slot.MORNING;
            if (choice == 2) return WorkShift.Slot.AFTERNOON;
            System.out.println("Lựa chọn ca không hợp lệ. Vui lòng nhập lại.");
        }
    }
    private WorkShift.Slot readAvailableSlot(LocalDate date, String ignoredId) {
        while (true) {
            WorkShift.Slot slot = readShiftSlot();
            if (slot == null) return null;
            boolean occupied = store.getShifts().stream().anyMatch(s -> s.getDate().equals(date)
                    && s.getStatus() != WorkShift.Status.CANCELLED && !s.getId().equalsIgnoreCase(ignoredId)
                    && slot.getStart().isBefore(s.getEnd()) && s.getStart().isBefore(slot.getEnd()));
            if (!occupied) return slot;
            System.out.println("Khung ca này đã có nhân viên. Vui lòng chọn ca khác hoặc hủy.");
        }
    }
    private WorkShift findShiftForMenu() {
        while (true) {
            String id = input.read("Mã ca (0 để hủy): ");
            if (id.equals("0")) return null;
            WorkShift shift = store.getShifts().stream().filter(s -> s.hasId(id)).findFirst().orElse(null);
            if (shift != null) return shift;
            System.out.println("Không tìm thấy ca '" + id + "'. Vui lòng nhập lại.");
        }
    }
    private void showWeeklySchedule() {
        LocalDate monday = readWeekStart();
        if (monday == null) return;
        System.out.printf("LỊCH TUẦN %s – %s%n", monday.format(InputHelper.DATE), monday.plusDays(6).format(InputHelper.DATE));
        int width = consoleWidth();
        if (width >= 154) printWeekTable(monday, 0, 7, width);
        else {
            printWeekTable(monday, 0, 4, width);
            System.out.println();
            printWeekTable(monday, 4, 3, width);
        }
    }
    private void printWeekTable(LocalDate monday, int firstDay, int days, int consoleWidth) {
        int labelWidth = consoleWidth >= 70 ? 17 : consoleWidth >= 50 ? 12 : 8;
        int dayWidth = Math.max(1, Math.min(18, (consoleWidth - labelWidth - 4 - days * 3) / days));
        StringBuilder border = new StringBuilder("+").append("-".repeat(labelWidth + 2)).append('+');
        for (int day = 0; day < days; day++) border.append("-".repeat(dayWidth + 2)).append('+');
        System.out.println(border);
        java.util.List<java.util.List<String>> headers = new java.util.ArrayList<>();
        for (int day = firstDay; day < firstDay + days; day++)
            headers.add(wrapWeekText((day == 6 ? "CN" : "T" + (day + 2)) + " "
                    + monday.plusDays(day).format(java.time.format.DateTimeFormatter.ofPattern("dd/MM")), dayWidth));
        printWeekRow("Ca làm", headers, labelWidth, dayWidth);
        System.out.println(border);
        for (WorkShift.Slot slot : WorkShift.Slot.values()) {
            java.util.List<java.util.List<String>> cells = new java.util.ArrayList<>();
            for (int day = firstDay; day < firstDay + days; day++)
                cells.add(weekCell(monday.plusDays(day), slot, dayWidth));
            printWeekRow((slot == WorkShift.Slot.MORNING ? "Sáng " : "Chiều ")
                    + slot.getStart() + "–" + slot.getEnd(), cells, labelWidth, dayWidth);
            System.out.println(border);
        }
    }
    private java.util.List<String> weekCell(LocalDate date, WorkShift.Slot slot, int width) {
        var shifts = store.getShifts().stream().filter(s -> s.getDate().equals(date) && s.getSlot() == slot)
                .sorted(java.util.Comparator.comparingInt((WorkShift s) -> s.getStatus() == WorkShift.Status.CANCELLED ? 1 : 0)
                        .thenComparing(WorkShift::getId)).toList();
        if (shifts.isEmpty()) return java.util.List.of("Trống");
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (WorkShift shift : shifts) {
            String status = switch (shift.statusAt(store.now())) {
                case SCHEDULED -> "";
                case COMPLETED -> "[H]";
                case CANCELLED -> "[X]";
            };
            String code = shift.getEmployeeId() + status;
            lines.addAll(wrapWeekText("Ca: " + shift.getId(), width));
            lines.addAll(wrapWeekText(code, width));
            Employee employee = employees.findById(shift.getEmployeeId());
            String name = employee == null ? "Không còn hồ sơ" : employee.getName();
            lines.add(name.length() <= width ? name : name.substring(0, width - 1) + "…");
        }
        return lines;
    }
    private void printWeekRow(String label, java.util.List<java.util.List<String>> cells, int labelWidth, int dayWidth) {
        java.util.List<String> labelLines = wrapWeekText(label, labelWidth);
        int height = Math.max(labelLines.size(), cells.stream().mapToInt(java.util.List::size).max().orElse(1));
        for (int line = 0; line < height; line++) {
            System.out.print("| " + padWeekCell(line < labelLines.size() ? labelLines.get(line) : "", labelWidth) + " |");
            for (java.util.List<String> cell : cells)
                System.out.print(" " + padWeekCell(line < cell.size() ? cell.get(line) : "", dayWidth) + " |");
            System.out.println();
        }
    }
    private String padWeekCell(String value, int width) {
        return value + " ".repeat(Math.max(0, width - value.length()));
    }
    private java.util.List<String> wrapWeekText(String value, int width) {
        if (value.isEmpty()) return java.util.List.of("");
        java.util.List<String> lines = new java.util.ArrayList<>();
        for (int pos = 0; pos < value.length(); pos += width)
            lines.add(value.substring(pos, Math.min(pos + width, value.length())));
        return lines;
    }
    private int consoleWidth() {
        for (String candidate : new String[] { System.getProperty("bookstore.console.width"), System.getenv("COLUMNS") }) {
            try { int width = Integer.parseInt(candidate); if (width > 0) return width; }
            catch (NumberFormatException ignored) { /* Try the next source. */ }
        }
        if (System.getProperty("os.name", "").startsWith("Windows")) {
            try {
                Process process = new ProcessBuilder("cmd.exe", "/c", "mode con").start();
                if (process.waitFor(2, java.util.concurrent.TimeUnit.SECONDS)) {
                    String output = new String(process.getInputStream().readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
                    var match = java.util.regex.Pattern.compile("(?im)(?:columns|cột)\\s*:\\s*(\\d+)").matcher(output);
                    if (match.find()) return Integer.parseInt(match.group(1));
                } else process.destroyForcibly();
            } catch (Exception ignored) { /* Use a safe width when no console is attached. */ }
        }
        return 100;
    }
    private void createShift() {
        LocalDate monday = readWeekStart(); if (monday == null) return;
        LocalDate date = readWorkDay(monday); if (date == null) return;
        if (YearMonth.from(date).isBefore(YearMonth.from(store.now()))) {
            System.out.println("Không thể thêm ca của tháng trước.");
            return;
        }
        WorkShift.Slot slot = readAvailableSlot(date, ""); if (slot == null) return;
        Employee employee = selectShiftEmployee(); if (employee == null) return;
        String id = store.nextShiftId(date, slot);
        store.addShift(new WorkShift(id, employee.getId(), date, slot, WorkShift.Status.SCHEDULED));
        System.out.println("Đã lưu ca " + id + " cho " + employee.getId() + " - " + employee.getName() + ".");
    }
    private void editShift() {
        WorkShift old = findShiftForMenu(); if (old == null) return;
        if (YearMonth.from(old.getDate()).isBefore(YearMonth.from(store.now()))) {
            System.out.println("Không thể sửa ca của tháng trước: " + old.getId() + ".");
            return;
        }
        if (old.getStatus() == WorkShift.Status.CANCELLED) {
            System.out.println("Ca " + old.getId() + " đã hủy; không thể thay nhân viên của ca lịch sử.");
            return;
        }
        Employee current = employees.findById(old.getEmployeeId());
        System.out.printf("Ca %s | %s | %s–%s | Hiện tại: %s - %s%n", old.getId(),
                old.getDate().format(InputHelper.DATE), old.getStart(), old.getEnd(), old.getEmployeeId(),
                current == null ? "Không còn hồ sơ" : current.getName());
        Employee employee = selectShiftEmployee(); if (employee == null) return;
        if (employee.getId().equalsIgnoreCase(old.getEmployeeId())) {
            System.out.println("Nhân viên này đã được phân vào ca " + old.getId() + ".");
            return;
        }
        store.saveShift(new WorkShift(old.getId(), employee.getId(), old.getDate(), old.getStart(), old.getEnd(), old.getStatus()));
        System.out.println("Đã đổi nhân viên ca " + old.getId() + " sang " + employee.getId() + " - " + employee.getName() + ".");
    }
    private void deleteShift() {
        WorkShift shift = findShiftForMenu(); if (shift == null) return;
        if (YearMonth.from(shift.getDate()).isBefore(YearMonth.from(store.now()))) {
            System.out.println("Không thể xóa ca của tháng trước: " + shift.getId() + ".");
            return;
        }
        while (true) {
            String answer = input.read("Xóa ca " + shift.getId() + " của " + shift.getEmployeeId() + "? (C/K): ");
            if (answer.equalsIgnoreCase("K")) return;
            if (answer.equalsIgnoreCase("C")) { store.deleteShifts(java.util.List.of(shift.getId())); System.out.println("Đã xóa ca."); return; }
            System.out.println("Vui lòng nhập C để xóa hoặc K để hủy.");
        }
    }
    private void showPayrollByEmployeeMonth() {
        Employee employee;
        while (true) {
            String id = input.readExistingCode("NV", "Mã nhân viên (0 để quay lại): ", "0");
            if (id.equals("0")) return;
            employee = employees.findById(id);
            if (employee != null) break;
            System.out.println("Không tìm thấy nhân viên " + id + ". Vui lòng nhập lại.");
        }
        YearMonth month;
        while (true) {
            String value = input.read("Tháng lương (MM/yyyy, 0 để quay lại): ");
            if (value.equals("0")) return;
            try { month = parseWorkMonth(value); break; }
            catch (DateTimeException | NumberFormatException error) { System.out.println("Tháng không hợp lệ. Vui lòng nhập lại, ví dụ 11/2026."); }
        }
        Payroll payroll = null;
        for (Payroll item : store.getPayrolls()) {
            if (item.getEmployeeId().equalsIgnoreCase(employee.getId()) && item.getMonth().equals(month)) {
                payroll = item;
                break;
            }
        }
        if (payroll == null) System.out.printf("Chưa có bảng lương tháng %02d/%04d cho %s - %s.%n",
                month.getMonthValue(), month.getYear(), employee.getId(), employee.getName());
        else printPayroll(payroll);
    }

    private static void invalidChoice() {
        System.out.println("Lựa chọn không hợp lệ.");
    }
}
