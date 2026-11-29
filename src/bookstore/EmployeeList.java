package bookstore;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;

public class EmployeeList {
    private Employee[] items;
    private int size;

    public EmployeeList() { items = new Employee[4]; }

    public void replaceAll(Employee[] values) {
        items = Arrays.copyOf(values, Math.max(4, values.length), Employee[].class);
        size = values.length;
    }

    public void add(Employee item) {
        if (item == null) throw new IllegalArgumentException("Dữ liệu không được null.");
        if (findById(item.getId()) != null) {
            throw new IllegalArgumentException("Mã đã tồn tại: " + item.getId());
        }
        if (size == items.length) items = Arrays.copyOf(items, items.length * 2);
        items[size++] = item;
    }

    public List<Employee> getAll() {
        return new ArrayList<>(Arrays.asList(Arrays.copyOf(items, size)));
    }

    public Employee findById(String id) {
        for (int i = 0; i < size; i++) {
            if (items[i].hasId(id)) return items[i];
        }
        return null;
    }

    public boolean delete(String id) {
        Employee item = findById(id);
        if (item == null) return false;
        for (int i = 0; i < size; i++) {
            if (items[i] == item) {
                for (int j = i; j < size - 1; j++) items[j] = items[j + 1];
                items[--size] = null;
                return true;
            }
        }
        return false;
    }
    public boolean updateById(String id, Employee replacement) {
        Employee old = findById(id);
        if (old == null) return false;
        for (int i = 0; i < size; i++) if (items[i] == old) {

            items[i] = replacement;
            return true;
        }
        return false;
    }

    private static final String[] POSITIONS = {"Quản lý", "Thu ngân"};

    private BookStore session;
    private InputHelper input;
    private AccountList accounts;

    void bindConsole(BookStore session, InputHelper input, AccountList accounts) {
        this.session = session;
        this.input = input;
        this.accounts = accounts;
    }


    void addEmployee() {
        Employee e = readEmployee(input.readNewCode("NV", "Mã nhân viên: "));
        ensureSingleManager(new Employee[] { e }, null);
        session.change(() -> session.getEmployees().add(e));
        System.out.println("Thêm nhân viên thành công! Đã lưu dữ liệu.");
    }

    void listEmployees() {
        int count = 0;
        for (Employee p : session.getEmployees().getAll()) { System.out.println(p); count++; }
        System.out.println("Số nhân viên: " + count);
    }

    void searchEmployees(int choice) {
        while (true) {
            String key = (choice == 5 ? input.readPhoneKeyword("Số điện thoại (0 để quay lại): ")
                    : input.read("Từ khóa (0 để quay lại): ")).toLowerCase(java.util.Locale.ROOT);
            if (key.equals("0")) break;
            if (key.isBlank()) { System.out.println("Vui lòng nhập từ khóa tìm kiếm."); continue; }
            int count = 0;
            for (Employee e : session.getEmployees().getAll()) {
                String value = choice == 4 ? e.getName() : choice == 5 ? e.getPhone() : e.getPosition();
                if (value.toLowerCase(java.util.Locale.ROOT).contains(key)) { System.out.println(e); count++; }
            }
            if (count > 0) { System.out.println("Số nhân viên tìm thấy: " + count); break; }
            System.out.println("Không tìm thấy nhân viên phù hợp. Vui lòng nhập lại.");
        }
    }

    void updateEmployee() {
        Employee e = requireEmployee();
        Employee replacement = readEmployee(e.getId());
        ensureSingleManager(new Employee[] { replacement }, e.getId());
        session.change(() -> { if (!session.getEmployees().updateById(e.getId(), replacement)) throw new IllegalStateException("Không tìm thấy nhân viên."); });
        System.out.println("Cập nhật nhân viên thành công! Đã lưu dữ liệu.");
    }

    void deleteEmployee() throws IOException {
        Employee e = requireEmployee();
        accounts.deleteEmployeeWithAccount(e.getId(), () -> session.change(() -> {
            if (!session.deletePerson(e.getId(), false)) throw new IllegalStateException("Không tìm thấy nhân viên.");
        }));
        System.out.println("Xóa nhân viên và tài khoản liên kết thành công! Đã lưu dữ liệu.");
    }

    void countByPosition() {
        var counts = new LinkedHashMap<String, Integer>();
        for (Employee e : session.getEmployees().getAll()) counts.merge(e.getPosition(), 1, Integer::sum);
        if (counts.isEmpty()) System.out.println("Chưa có nhân viên.");
        counts.forEach((role, count) -> System.out.println(role + ": " + count));
        if (!counts.isEmpty()) System.out.println("Thống kê nhân viên theo chức vụ thành công.");
    }

    void addEmployees() {
        int n = input.readInt("Số lượng nhân viên cần thêm (1..1000): ");
        if (n < 1 || n > 1000) throw new IllegalArgumentException("Số lượng phải trong 1..1000.");
        Employee[] batch = new Employee[n];
        for (int i = 0; i < n; i++) {
            System.out.println("Nhân viên thứ " + (i + 1) + "/" + n);
            batch[i] = readEmployee(input.readNewCode("NV", "Mã nhân viên: "));
        }
        ensureSingleManager(batch, null);
        session.change(() -> { for (Employee item : batch) session.getEmployees().add(item); });
        System.out.println("Đã thêm " + n + " nhân viên vào danh sách. Đã lưu dữ liệu.");
    }

    private Employee requireEmployee() {
        String id = input.readExistingCode("NV", "Mã nhân viên: ");
        Employee e = session.getEmployees().findById(id);
        if (e == null) throw new IllegalArgumentException("Không tìm thấy nhân viên có mã " + id);
        System.out.println("Đã tìm thấy nhân viên: " + e.getId() + " - " + e.getName());
        return e;
    }
    void findEmployee() {
        while (true) {
            String id = input.readExistingCode("NV", "Mã nhân viên (0 để quay lại): ", "0");
            if (id.equals("0")) return;
            Employee employee = session.getEmployees().findById(id);
            if (employee != null) {
                System.out.println("Tìm nhân viên theo mã thành công:\n" + employee);
                return;
            }
            System.out.println("Sai mã nhân viên: " + id + ". Vui lòng nhập lại.");
        }
    }
    private Employee readEmployee(String id) {
        String name = input.read("Họ tên: ");
        String phone = readPhone();
        return new Employee(id, name, phone, readPosition());
    }
    private String readPhone() {
        return input.readPhone("Điện thoại (10 chữ số, bắt đầu bằng 0): ");
    }
    private String readPosition() {
        System.out.println("Chọn chức vụ:");
        for (int i = 0; i < POSITIONS.length; i++) System.out.println((i + 1) + ". " + POSITIONS[i]);
        while (true) {
            int choice = input.readInt("Chức vụ: ");
            if (choice >= 1 && choice <= POSITIONS.length) return POSITIONS[choice - 1];
            System.out.println("Lựa chọn không hợp lệ. Hãy chọn từ 1 đến " + POSITIONS.length + ".");
        }
    }
    private void ensureSingleManager(Employee[] proposed, String replacingId) {
        int managers = 0;
        for (Employee current : session.getEmployees().getAll()) {
            if ((replacingId == null || !current.getId().equalsIgnoreCase(replacingId))
                    && current.getPosition().equalsIgnoreCase("Quản lý")) managers++;
        }
        for (Employee employee : proposed)
            if (employee.getPosition().equalsIgnoreCase("Quản lý")) managers++;
        if (managers > 1) throw new IllegalArgumentException("Cửa hàng chỉ được có một quản lý.");
    }
}
