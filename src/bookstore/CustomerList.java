package bookstore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class CustomerList {
    private Customer[] items;
    private int size;

    public CustomerList() { items = new Customer[4]; }

    public void replaceAll(Customer[] values) {
        items = Arrays.copyOf(values, Math.max(4, values.length), Customer[].class);
        size = values.length;
    }

    public void add(Customer item) {
        if (item == null) throw new IllegalArgumentException("Dữ liệu không được null.");
        if (findById(item.getId()) != null) {
            throw new IllegalArgumentException("Mã đã tồn tại: " + item.getId());
        }
        if (size == items.length) items = Arrays.copyOf(items, items.length * 2);
        checkPhone(item, null);
        items[size++] = item;
    }

    public List<Customer> getAll() {
        return new ArrayList<>(Arrays.asList(Arrays.copyOf(items, size)));
    }

    public Customer findById(String id) {
        for (int i = 0; i < size; i++) {
            if (items[i].hasId(id)) return items[i];
        }
        return null;
    }

    public boolean delete(String id) {
        Customer item = findById(id);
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
    public boolean updateById(String id, Customer replacement) {
        Customer old = findById(id);
        if (old == null) return false;
        for (int i = 0; i < size; i++) if (items[i] == old) {
            checkPhone(replacement, old);
            items[i] = replacement;
            return true;
        }
        return false;
    }
    private void checkPhone(Customer value, Customer ignored) {
        for (int i = 0; i < size; i++)
            if (items[i] != ignored && items[i].getPhone().equals(value.getPhone()))
                throw new IllegalArgumentException("Số điện thoại khách hàng đã tồn tại.");
    }
    public boolean addCustomer(Customer customer) {
        AccountList.require(AccountList.Permission.MANAGE_CUSTOMERS);
        if (customer == null) return false;
        if (findById(customer.getId()) != null) return false;
        if (getAll().stream().anyMatch(c -> c.getPhone().equals(customer.getPhone())))
            throw new IllegalArgumentException("Số điện thoại khách hàng đã tồn tại.");
        add(customer);
        return true;
    }

    public List<Customer> getCustomers() {
        AccountList.require(AccountList.Permission.READ_CUSTOMERS);
        return getAll();
    }

    public Customer findCustomer(String id) {
        AccountList.require(AccountList.Permission.READ_CUSTOMERS);
        return findById(id);
    }

    private BookStore session;
    private InputHelper input;
    private InvoiceList invoices;

    void bindConsole(BookStore session, InputHelper input) {
        this.session = session;
        this.input = input;
        this.invoices = session.getInvoices();
    }


    void addCustomer(boolean printSuccess) {
        session.addCustomer(readCustomer(input.readNewCode("KH", "Mã khách hàng: ")));
        if (printSuccess) System.out.println("Thêm khách hàng thành công! Đã lưu dữ liệu.");
    }

    void updateCustomer(Customer current, int field, boolean printSuccess) {
        if (updateCustomerFields(current, field) && printSuccess) {
            System.out.println("Cập nhật khách hàng thành công! Đã lưu dữ liệu.");
        }
    }

    void deleteCustomer() {
        Customer c = requireCustomer();
        session.deleteCustomer(c.getId());
        System.out.println("Xóa khách hàng thành công! Đã lưu dữ liệu.");
    }

    void rankCustomersBySpending() {
        Customer[] customers = this.getCustomers().toArray(new Customer[0]);
        java.util.Arrays.sort(customers, java.util.Comparator.comparingDouble((Customer c) -> total(c.getId())).reversed());
        System.out.println("Mã | Họ tên | Số hóa đơn | Tổng chi tiêu (VNĐ)");
        for (Customer c : customers) System.out.printf("%s | %s | %d | %,.0f%n", c.getId(), c.getName(), invoices.history(c.getId()).length, total(c.getId()));
        System.out.println(customers.length == 0 ? "Chưa có khách hàng để thống kê." : "Đã thống kê chi tiêu của " + customers.length + " khách hàng.");
    }

    void addCustomers() {
        int n = input.readInt("Số lượng khách hàng cần thêm (1..1000): ");
        if (n < 1 || n > 1000) throw new IllegalArgumentException("Số lượng phải trong 1..1000.");
        Customer[] batch = new Customer[n];
        for (int i = 0; i < n; i++) {
            System.out.println("Khách hàng thứ " + (i + 1) + "/" + n);
            batch[i] = readCustomer(input.readNewCode("KH", "Mã khách hàng: "));
        }
        session.addCustomers(batch);
        System.out.println("Đã thêm " + n + " khách hàng vào danh sách. Đã lưu dữ liệu.");
    }

    void findCustomersByNameOrPhone(boolean byPhone) {
        while (true) {
            String key = byPhone ? input.readPhoneKeyword("Số điện thoại (0 để quay lại): ")
                    : input.read("Tên hoặc từ khóa (0 để quay lại): ");
            if (key.equals("0")) break;
            if (key.isBlank()) { System.out.println("Vui lòng nhập từ khóa tìm kiếm."); continue; }
            int count = 0;
            for (Customer c : this.getCustomers()) {
                String value = byPhone ? c.getPhone() : c.getName();
                if (value.toLowerCase(java.util.Locale.ROOT).contains(key.toLowerCase(java.util.Locale.ROOT))) {
                    System.out.println(c);
                    count++;
                }
            }
            if (count > 0) { System.out.println("Số khách hàng tìm thấy: " + count); break; }
            System.out.println("Không tìm thấy khách hàng phù hợp. Vui lòng nhập lại.");
        }
    }

    private Customer readCustomer(String id) { return new Customer(id, input.read("Họ tên: "), input.readPhone("Điện thoại: ")); }
    void findByName() {
        while (true) {
            String key = input.read("Tên hoặc từ khóa (0 để quay lại): ").toLowerCase(java.util.Locale.ROOT);
            if (key.equals("0")) return;
            if (key.isBlank()) { System.out.println("Vui lòng nhập tên hoặc từ khóa."); continue; }
            int count = 0;
            for (Customer customer : this.getCustomers()) {
                if (customer.getName().toLowerCase(java.util.Locale.ROOT).contains(key)) {
                    System.out.println(customer);
                    count++;
                }
            }
            if (count > 0) { System.out.println("Số khách hàng tìm thấy: " + count); return; }
            System.out.println("Không tìm thấy khách hàng phù hợp. Vui lòng nhập lại.");
        }
    }
    Customer selectCustomerForUpdate() {
        Customer current = requireCustomer();
        System.out.println("Hiện tại: " + current);
        return current;
    }

    private boolean updateCustomerFields(Customer current, int field) {
        switch (field) {
            case 0 -> { System.out.println("Đã hủy sửa thông tin."); return false; }
            case 1 -> session.updateCustomer(new Customer(current.getId(), input.read("Họ tên mới: "), current.getPhone()));
            case 2 -> {
                while (true) {
                    String phone = input.readPhone("Số điện thoại mới: ");
                    boolean duplicate = this.getCustomers().stream().anyMatch(c ->
                            !c.getId().equalsIgnoreCase(current.getId()) && c.getPhone().equals(phone));
                    if (duplicate) { System.out.println("Số điện thoại khách hàng đã tồn tại. Vui lòng nhập lại."); continue; }
                    session.updateCustomer(new Customer(current.getId(), current.getName(), phone));
                    break;
                }
            }
            case 3 -> {
                String id = input.readNewCode("KH", "Mã khách hàng mới: ");
                session.renameCustomer(current.getId(), new Customer(id, current.getName(), current.getPhone()));
            }
            default -> throw new IllegalArgumentException("Lựa chọn không hợp lệ.");
        }
        return true;
    }
    private Customer requireCustomer() {
        String id = input.readExistingCode("KH", "Mã khách hàng: ");
        Customer c = this.findCustomer(id);
        if (c != null) System.out.println("Tìm khách hàng thành công.");
        if (c == null) throw new IllegalArgumentException("Không tìm thấy khách hàng có mã " + id);
        return c;
    }
    private double total(String id) { return java.util.Arrays.stream(invoices.history(id)).mapToDouble(Invoice::getTotal).sum(); }
    void history(int mode) {
        Customer c = requireCustomer();
        Invoice[] invoices = this.invoices.history(c.getId());
        System.out.println(c.getId() + " - " + c.getName() + " | SĐT: " + c.getPhone());
        if (invoices.length == 0) { System.out.println("Khách hàng chưa có giao dịch nào."); return; }
        if (mode == 8) for (Invoice i : invoices) InputHelper.invoice(i);
        if (mode == 8 || mode == 9) System.out.println("Tổng số hóa đơn: " + invoices.length);
        if (mode == 8 || mode == 10) System.out.printf("Tổng chi tiêu: %,.0f VNĐ%n", total(c.getId()));
        if (mode == 8 || mode == 11) System.out.println("Lần mua gần nhất: " + invoices[invoices.length - 1].getPaymentDate().format(InputHelper.DATE));
    }

    void showCustomers() {
        System.out.printf("%-8s %-25s %-15s%n", "Mã", "Tên", "SĐT");
        for (Customer c : this.getCustomers())
            System.out.println(c);
        System.out.println("Số khách hàng: " + this.getCustomers().size());
    }

    void findCustomer() {
        while (true) {
            String id = input.readExistingCode("KH", "Mã khách hàng (0 để quay lại): ", "0");
            if (id.equals("0")) return;
            Customer c = this.findCustomer(id);
            if (c != null) { System.out.println(c); return; }
            System.out.println("Sai mã khách hàng: " + id + ". Vui lòng nhập lại.");
        }
    }
}
