package bookstore;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

public class AccountList {
    private Account[] accounts = new Account[4];
    private int size;
    public void add(Account account) {
        if (account == null) throw new IllegalArgumentException("Tài khoản không được null.");
        if (findById(account.getId()) != null) throw new IllegalArgumentException("Mã tài khoản đã tồn tại.");
        if (findByUsername(account.getUsername()) != null) throw new IllegalArgumentException("Tên đăng nhập đã tồn tại.");
        if (!account.getEmployeeId().isBlank() && isEmployeeLinked(account.getEmployeeId(), null))
            throw new IllegalArgumentException("Nhân viên đã được liên kết với tài khoản khác.");
        if (size == accounts.length) accounts = Arrays.copyOf(accounts, accounts.length * 2);
        accounts[size++] = account;
    }
    public Account findById(String id) {
        if (id == null) return null;
        for (int i = 0; i < size; i++) if (accounts[i].getId().equalsIgnoreCase(id.trim())) return accounts[i];
        return null;
    }
    public Account findByUsername(String username) {
        if (username == null) return null;
        String key = username.trim().toLowerCase(Locale.ROOT);
        for (int i = 0; i < size; i++) if (accounts[i].getUsername().equals(key)) return accounts[i];
        return null;
    }
    public List<Account> getAll() { return List.copyOf(Arrays.asList(Arrays.copyOf(accounts, size))); }
    public boolean deleteById(String id) {
        Account value = findById(id);
        if (value == null) return false;
        int index = 0;
        while (accounts[index] != value) index++;
        System.arraycopy(accounts, index + 1, accounts, index, size - index - 1);
        accounts[--size] = null;
        return true;
    }
    public void replace(Account replacement) {
        Account current = findById(replacement.getId());
        if (current == null) throw new IllegalArgumentException("Không tìm thấy tài khoản cần cập nhật.");
        Account duplicate = findByUsername(replacement.getUsername());
        if (duplicate != null && duplicate != current) throw new IllegalArgumentException("Tên đăng nhập đã tồn tại.");
        if (!replacement.getEmployeeId().isBlank() && isEmployeeLinked(replacement.getEmployeeId(), current))
            throw new IllegalArgumentException("Nhân viên đã được liên kết với tài khoản khác.");
        for (int i = 0; i < size; i++) if (accounts[i] == current) { accounts[i] = replacement; return; }
    }
    private boolean isEmployeeLinked(String employeeId, Account ignored) {
        for (int i = 0; i < size; i++)
            if (accounts[i] != ignored && accounts[i].getEmployeeId().equalsIgnoreCase(employeeId)) return true;
        return false;
    }
    public void replaceAll(Account[] values) {
        AccountList checked = new AccountList();
        for (Account value : values) checked.add(value);
        accounts = checked.accounts; size = checked.size;
    }
    public AccountList() { }
    private StoreFile file;
    private EmployeeList employees;
    private BookStore workSchedule;
    void configure(StoreFile file, EmployeeList employees, BookStore workSchedule) {
        this.file = file;
        this.employees = employees;
        this.workSchedule = workSchedule;
    }
    public AccountList repository() {
        AccountList.require(AccountList.Permission.MANAGE_ACCOUNTS);
        return this;
    }
    /** Remove a linked employee account and roll it back if the employee change fails. */
    public void deleteEmployeeWithAccount(String employeeId, Runnable deleteEmployee) throws IOException {
        AccountList.require(AccountList.Permission.MANAGE_EMPLOYEES);
        var linked = this.getAll().stream()
                .filter(a -> a.getEmployeeId().equalsIgnoreCase(employeeId)).toList();
        if (linked.stream().anyMatch(a -> a.getRole() == Account.Role.ADMIN))
            throw new IllegalStateException("Không thể xóa nhân viên đang liên kết tài khoản Admin.");
        if (!linked.isEmpty()) {
            for (Account account : linked) this.deleteById(account.getId());
            try { file.save(this); }
            catch (IOException | RuntimeException error) {
                for (Account account : linked) this.add(account);
                throw error;
            }
        }
        try { deleteEmployee.run(); }
        catch (RuntimeException error) {
            if (!linked.isEmpty()) {
                for (Account account : linked) this.add(account);
                try { file.save(this); }
                catch (IOException restoreError) { error.addSuppressed(restoreError); }
            }
            throw error;
        }
    }
    public void bootstrapAdmin(String username, char[] password) throws IOException {
        bootstrapAdmin(username, password, "");
    }
    public void bootstrapAdmin(String username, char[] password, String managerEmployeeId) throws IOException {
        if (!this.getAll().isEmpty()) throw new IllegalStateException("Tài khoản đã được khởi tạo.");
        Account admin = new Account("A001", username, Account.hash(password), Account.Role.ADMIN,
                managerEmployeeId, true, false);
        this.add(admin);
        try { file.save(this); } catch (IOException | RuntimeException e) { this.deleteById(admin.getId()); throw e; }
    }
    public Account createEmployee(String username, String employeeId, Employee employee, char[] password) throws IOException {
        AccountList.require(AccountList.Permission.MANAGE_ACCOUNTS);
        if (employee == null || !employee.getId().equalsIgnoreCase(employeeId)) throw new IllegalArgumentException("Nhân viên liên kết không hợp lệ.");
        if (this.getAll().stream().anyMatch(a -> a.getEmployeeId().equalsIgnoreCase(employeeId)))
            throw new IllegalArgumentException("Nhân viên đã có tài khoản.");
        String id = String.format(Locale.ROOT, "A%03d", this.getAll().size() + 1);
        while (this.findById(id) != null) id = String.format(Locale.ROOT, "A%03d", Integer.parseInt(id.substring(1)) + 1);
        Account account = new Account(id, username, Account.hash(password), Account.Role.EMPLOYEE,
                employeeId, true, false);
        this.add(account);
        try { file.save(this); } catch (IOException | RuntimeException e) { this.deleteById(id); throw e; }
        return account;
    }
    public void setActive(String id, boolean active) throws IOException {
        AccountList.require(AccountList.Permission.MANAGE_ACCOUNTS);
        Account account = requireAccount(id);
        if (!active && account == AccountList.currentAccount())
            throw new IllegalStateException("Hãy đăng xuất trước khi Admin tự khóa tài khoản của mình.");
        if (!active && account.getRole() == Account.Role.ADMIN && this.getAll().stream()
                .filter(a -> a.getRole() == Account.Role.ADMIN && a.isActive()).count() <= 1)
            throw new IllegalStateException("Không thể khóa Admin đang hoạt động cuối cùng.");
        boolean before = account.isActive(); account.setActive(active);
        try { file.save(this); } catch (IOException | RuntimeException e) { account.setActive(before); throw e; }
    }
    public void resetEmployeePassword(String id, char[] password) throws IOException {
        AccountList.require(AccountList.Permission.MANAGE_ACCOUNTS);
        Account account = requireAccount(id);
        if (account.getRole() != Account.Role.EMPLOYEE) throw new IllegalArgumentException("Chỉ Admin mới được đặt lại mật khẩu Admin.");
        rotateWithPassword(account, password, false);
    }
    public void updateAccount(String id, String username, Account.Role role, String employeeId, Employee linkedEmployee) throws IOException {
        AccountList.require(AccountList.Permission.MANAGE_ACCOUNTS);
        Account current = requireAccount(id);
        if (current == AccountList.currentAccount()) throw new IllegalStateException("Không thể sửa vai trò/tên đăng nhập của phiên đang dùng.");
        if (role == Account.Role.EMPLOYEE && (linkedEmployee == null || !linkedEmployee.getId().equalsIgnoreCase(employeeId)))
            throw new IllegalArgumentException("Cần chọn nhân viên có trong danh sách.");
        if (employeeId != null && !employeeId.isBlank() && this.getAll().stream().anyMatch(a -> !a.getId().equalsIgnoreCase(id)
                && a.getEmployeeId().equalsIgnoreCase(employeeId))) throw new IllegalArgumentException("Nhân viên đã liên kết tài khoản khác.");
        if (current.getRole() == Account.Role.ADMIN && role != Account.Role.ADMIN && current.isActive()
                && this.getAll().stream().filter(a -> a.getRole() == Account.Role.ADMIN && a.isActive()).count() <= 1)
            throw new IllegalStateException("Không thể hạ quyền Admin đang hoạt động cuối cùng.");
        Account replacement = new Account(current.getId(), username, current.getPasswordHash(), role,
                role == Account.Role.EMPLOYEE ? employeeId : current.getEmployeeId(), current.isActive(), current.mustChangePassword());
        this.replace(replacement);
        try { file.save(this); } catch (IOException | RuntimeException e) { this.replace(current); throw e; }
    }
    public void updateOwnPassword(char[] oldPassword, char[] newPassword, AccountList session) throws IOException {
        AccountList.require(AccountList.Permission.CHANGE_PASSWORD);
        Account account = session.loggedInAccount();
        if (account == null || account != AccountList.currentAccount()
                || !Account.verify(oldPassword, account.getPasswordHash())) throw new IllegalArgumentException("Mật khẩu hiện tại không đúng.");
        rotateWithPassword(account, newPassword, false);
    }
    private void rotateWithPassword(Account account, char[] password, boolean force) throws IOException {
        String oldHash = account.getPasswordHash(); boolean oldForce = account.mustChangePassword();
        account.setPasswordHash(Account.hash(password), force);
        try { file.save(this); } catch (IOException | RuntimeException e) { account.setPasswordHash(oldHash, oldForce); throw e; }
    }
    private Account requireAccount(String id) {
        Account account = this.findById(id);
        if (account == null) throw new IllegalArgumentException("Không tìm thấy tài khoản.");
        return account;
    }
    private Account currentAccount;
    public void login(Account account) {
        if (account == null || !account.isActive()) throw new IllegalArgumentException("Tài khoản không hoạt động.");
        if (account.getRole() == Account.Role.EMPLOYEE) {
            if (employees == null || employees.findById(account.getEmployeeId()) == null)
                throw new IllegalArgumentException("Tài khoản " + account.getUsername() + " không liên kết hồ sơ nhân viên hợp lệ: " + account.getEmployeeId());
            if (workSchedule == null || workSchedule.findWorkingShift(account.getEmployeeId(), workSchedule.now()) == null)
                throw new IllegalArgumentException("Bạn chưa được phân ca vào thời điểm này");
        }
        currentAccount = account;
    }
    public Account loggedInAccount() { return currentAccount; }
    public boolean isAuthenticated() { return currentAccount != null && currentAccount.isActive(); }
    public void logout() { currentAccount = null; }
    public enum Permission { READ_BOOKS, MANAGE_BOOKS, READ_CUSTOMERS, MANAGE_CUSTOMERS, DELETE_CUSTOMERS,
        MANAGE_EMPLOYEES, CREATE_INVOICE, VIEW_OWN_INVOICES, VIEW_ALL_INVOICES, VIEW_INVENTORY,
        MANAGE_INVENTORY, MANAGE_SUPPLIERS, VIEW_REPORTS, MANAGE_ACCOUNTS, CHANGE_PASSWORD }
    private static AccountList session;
    public static void enable(AccountList manager) { session = java.util.Objects.requireNonNull(manager); }
    public static Account currentAccount() { return session == null ? null : session.loggedInAccount(); }
    public static boolean isAdmin() { return currentAccount() != null && currentAccount().getRole() == Account.Role.ADMIN; }
    static String shiftAccountProblem(String employeeId) {
        if (session == null) return "Chưa có danh sách tài khoản để kiểm tra nhân viên " + employeeId + ".";
        var linked = session.getAll().stream().filter(a -> a.getEmployeeId().equalsIgnoreCase(employeeId)).toList();
        for (Account account : linked) if (account.getRole() == Account.Role.ADMIN && account.isActive())
            return "Nhân viên " + employeeId + " liên kết tài khoản Admin đang hoạt động '" + account.getUsername() + "'; không được phân ca.";
        if (linked.isEmpty()) return "Nhân viên " + employeeId + " chưa có tài khoản nhân viên liên kết.";
        if (linked.stream().anyMatch(a -> a.getRole() == Account.Role.ADMIN)
                && linked.stream().noneMatch(a -> a.getRole() == Account.Role.EMPLOYEE && a.isActive()))
            return "Nhân viên " + employeeId + " chỉ có tài khoản Admin; không được phân ca.";
        if (linked.stream().noneMatch(a -> a.getRole() == Account.Role.EMPLOYEE && a.isActive()))
            return "Tài khoản nhân viên liên kết với " + employeeId + " đang bị khóa.";
        return null;
    }
    static void requireShiftAccount(String employeeId) {
        String problem = shiftAccountProblem(employeeId);
        if (problem != null) throw new IllegalArgumentException(problem);
    }
    public static void require(Permission permission) {
        Account account = currentAccount();
        if (account == null || !account.isActive()) throw new SecurityException("Vui lòng đăng nhập để sử dụng chức năng.");
        boolean allowed = switch (permission) {
            case READ_BOOKS, READ_CUSTOMERS, VIEW_INVENTORY, CREATE_INVOICE, VIEW_OWN_INVOICES, CHANGE_PASSWORD -> true;
            case MANAGE_CUSTOMERS -> true;
            case MANAGE_BOOKS, DELETE_CUSTOMERS, MANAGE_EMPLOYEES, VIEW_ALL_INVOICES,
                    MANAGE_INVENTORY, MANAGE_SUPPLIERS, VIEW_REPORTS, MANAGE_ACCOUNTS -> account.getRole() == Account.Role.ADMIN;
        };
        if (!allowed) throw new SecurityException("Tài khoản " + account.getRole() + " không có quyền thực hiện thao tác này.");
        if (account.getRole() == Account.Role.EMPLOYEE && session.workSchedule != null
                && switch (permission) {
                    case READ_BOOKS, READ_CUSTOMERS, MANAGE_CUSTOMERS, CREATE_INVOICE, VIEW_INVENTORY -> true;
                    default -> false;
                }) session.workSchedule.requireWorkingShift(account.getEmployeeId(), session.workSchedule.now());
    }
    public Account login(String username, char[] password) {
        Account account = findByUsername(username == null ? "" : username.trim().toLowerCase(Locale.ROOT));
        if (account == null || !account.isActive() || !Account.verify(password, account.getPasswordHash()))
            throw new IllegalArgumentException("Tên đăng nhập hoặc mật khẩu không đúng, hoặc tài khoản đã bị khóa.");
        login(account);
        return account;
    }

    private InputHelper input;

    void bindConsole(InputHelper input) {
        this.input = input;
    }

    void bootstrapAdmin() throws IOException {
        if (this.getAll().isEmpty()) {
            System.out.println("Thiết lập Admin đầu tiên (mật khẩu tối thiểu 3 ký tự).");
            while (this.getAll().isEmpty()) {
                String username = input.read("Tên đăng nhập Admin (3-32 ký tự): ");
                char[] password = input.readPassword("Mật khẩu Admin: ");
                char[] confirmation = input.readPassword("Nhập lại mật khẩu Admin: ");
                try {
                    if (!Arrays.equals(password, confirmation)) {
                        System.out.println("Mật khẩu xác nhận không khớp.");
                        continue;
                    }
                    String managerId = employees.getAll().stream()
                            .filter(employee -> employee.getPosition().equalsIgnoreCase("Quản lý"))
                            .map(Employee::getId).findFirst().orElse("");
                    this.bootstrapAdmin(username, password, managerId);
                } finally {
                    Arrays.fill(password, '\0');
                    Arrays.fill(confirmation, '\0');
                }
            }
        }
    }

    Account login(String username) throws IOException {
        char[] password = input.readPassword("Mật khẩu: ");
        Account account;
        try {
            account = this.login(username, password);
        } finally {
            Arrays.fill(password, '\0');
        }
        System.out.println("Đăng nhập thành công. Xin chào " + account.getUsername() + " (" + account.getRole() + ").");
        if (account.mustChangePassword()) forcePasswordChange();
        return account;
    }

    void logoutFromMenu() {
        this.logout();
        System.out.println("Đã đăng xuất.");
    }

    private void forcePasswordChange() throws IOException {
        System.out.println("Bạn phải đổi mật khẩu tạm trước khi sử dụng hệ thống.");
        while (true) {
            char[] oldPassword = input.readPassword("Mật khẩu tạm hiện tại: ");
            char[] next = input.readPassword("Mật khẩu mới (3-128 ký tự): ");
            char[] confirm = input.readPassword("Nhập lại mật khẩu mới: ");
            try {
                if (!Arrays.equals(next, confirm)) { System.out.println("Mật khẩu xác nhận không khớp."); continue; }
                this.updateOwnPassword(oldPassword, next, this);
                System.out.println("Đã đổi mật khẩu.");
                return;
            } catch (IllegalArgumentException e) { System.out.println(e.getMessage()); }
            finally { Arrays.fill(oldPassword, '\0'); Arrays.fill(next, '\0'); Arrays.fill(confirm, '\0'); }
        }
    }

    void changePassword() {
        while (true) {
            char[] oldPassword = input.readPassword("Mật khẩu hiện tại: ");
            char[] next = input.readPassword("Mật khẩu mới (3-128 ký tự): ");
            char[] confirm = input.readPassword("Nhập lại mật khẩu mới: ");
            try {
                if (!Arrays.equals(next, confirm)) { System.out.println("Mật khẩu xác nhận không khớp."); continue; }
                this.updateOwnPassword(oldPassword, next, this);
                System.out.println("Đổi mật khẩu thành công.");
                return;
            } catch (IllegalArgumentException | IOException e) { System.out.println("Không thể đổi mật khẩu: " + e.getMessage()); }
            finally { Arrays.fill(oldPassword, '\0'); Arrays.fill(next, '\0'); Arrays.fill(confirm, '\0'); }
        }
    }

    void resetEmployeePassword() throws IOException {
        String id = input.read("Mã tài khoản nhân viên: ");
        char[] password = readConfirmedPassword();
        try {
            this.resetEmployeePassword(id, password);
            System.out.println("Đã đặt mật khẩu mới cho tài khoản.");
        } finally { Arrays.fill(password, '\0'); }
    }

    void lockAccount() throws IOException {
        this.setActive(input.read("Mã tài khoản cần khóa: "), false);
        System.out.println("Đã khóa tài khoản.");
    }

    void unlockAccount() throws IOException {
        this.setActive(input.read("Mã tài khoản cần mở khóa: "), true);
        System.out.println("Đã mở khóa tài khoản.");
    }

    void listAccounts() {
        for (Account account : this.repository().getAll()) printAccount(account);
    }
    void findAccount() {
        while (true) {
            String key = input.read("Mã hoặc tên đăng nhập (0 để quay lại): ");
            if (key.equals("0")) return;
            if (key.isBlank()) { System.out.println("Vui lòng nhập mã hoặc tên đăng nhập."); continue; }
            Account account = this.repository().findById(key);
            if (account == null) account = this.repository().findByUsername(key);
            if (account != null) { printAccount(account); return; }
            System.out.println("Sai mã hoặc tên đăng nhập tài khoản. Vui lòng nhập lại.");
        }
    }
    private void printAccount(Account account) {
        System.out.printf("%s | %-20s | %-8s | nhân viên: %-8s | %s | %s%n", account.getId(), account.getUsername(),
                account.getRole(), account.getEmployeeId().isBlank() ? "-" : account.getEmployeeId(),
                account.isActive() ? "Hoạt động" : "Đã khóa", account.mustChangePassword() ? "Cần đổi mật khẩu" : "");
    }
    void createEmployeeAccount() throws IOException {
        String employeeId = input.readExistingCode("NV", "Mã nhân viên: ");
        Employee employee = employees.findById(employeeId);
        if (employee == null) throw new IllegalArgumentException("Không tìm thấy nhân viên.");
        String username = input.read("Tên đăng nhập mới: ");
        char[] password = readConfirmedPassword();
        try {
            Account created = this.createEmployee(username, employeeId, employee, password);
            System.out.println("Tạo tài khoản thành công: " + created.getId());
        } finally { Arrays.fill(password, '\0'); }
    }
    private char[] readConfirmedPassword() {
        while (true) {
            char[] password = input.readPassword("Mật khẩu (3-128 ký tự): ");
            char[] confirmation = input.readPassword("Nhập lại mật khẩu: ");
            if (Arrays.equals(password, confirmation)) {
                Arrays.fill(confirmation, '\0');
                return password;
            }
            Arrays.fill(password, '\0');
            Arrays.fill(confirmation, '\0');
            System.out.println("Mật khẩu xác nhận không khớp. Vui lòng nhập lại.");
        }
    }
    void updateAccount() throws IOException {
        String id = input.read("Mã tài khoản cần sửa: ");
        Account current = this.repository().findById(id);
        if (current == null) throw new IllegalArgumentException("Không tìm thấy tài khoản.");
        String username = input.read("Tên đăng nhập mới: ");
        System.out.println("1. ADMIN\n2. EMPLOYEE");
        int choice = input.readInt("Vai trò mới: ");
        Account.Role role = switch (choice) { case 1 -> Account.Role.ADMIN; case 2 -> Account.Role.EMPLOYEE;
            default -> throw new IllegalArgumentException("Vai trò không hợp lệ."); };
        String employeeId = current.getEmployeeId(); Employee linked = null;
        if (role == Account.Role.EMPLOYEE) {
            employeeId = input.readExistingCode("NV", "Mã nhân viên liên kết: ");
            linked = employees.findById(employeeId);
        }
        this.updateAccount(id, username, role, employeeId, linked);
        System.out.println("Đã cập nhật tài khoản.");
    }
}
