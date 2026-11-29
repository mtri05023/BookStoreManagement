package bookstore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class SupplierList {
    public SupplierList() { }
    private Supplier[] suppliers = new Supplier[4];
    private int size;

    public void replaceAll(Supplier[] values) {
        suppliers = Arrays.copyOf(values, Math.max(4, values.length));
        size = values.length;
    }
     public void add(Supplier supplier) {
        if (supplier == null) throw new IllegalArgumentException("Nhà cung cấp không được để trống.");
        if (findById(supplier.getId()) != null) throw new IllegalArgumentException("Mã nhà cung cấp đã tồn tại: " + supplier.getId());
        if (size == suppliers.length) suppliers = Arrays.copyOf(suppliers, suppliers.length * 2);
        suppliers[size++] = supplier;
    }
     public List<Supplier> getAll() { return new ArrayList<>(Arrays.asList(Arrays.copyOf(suppliers, size))); }
     public Supplier findById(String id) {
        if (id == null) return null;
        for (int i = 0; i < size; i++) if (suppliers[i].getId().equalsIgnoreCase(id.trim())) return suppliers[i];
        return null;
    }
     public boolean delete(String id) {
        Supplier found = findById(id);
        if (found == null) return false;
        for (int i = 0; i < size; i++) if (suppliers[i] == found) {
            System.arraycopy(suppliers, i + 1, suppliers, i, size - i - 1);
            suppliers[--size] = null;
            return true;
        }
        return false;
    }

    private BookStore session;
    private InputHelper input;

    void bindConsole(BookStore session, InputHelper input) {
        this.session = session;
        this.input = input;
    }


    void addSupplier() {
        Supplier supplier = readSupplier(input.readNewCode("NCC", "Mã nhà cung cấp: "));
        session.change(() -> session.getSuppliers().add(supplier));
        System.out.println("Thêm nhà cung cấp thành công! Đã lưu dữ liệu.");
    }

    void updateSupplier() {
        Supplier current = requireSupplier();
        Supplier replacement = readSupplier(current.getId());
        session.change(() -> {
            Supplier live = session.getSuppliers().findById(current.getId());
            live.setName(replacement.getName());
            live.setPhone(replacement.getPhone());
        });
        System.out.println("Cập nhật nhà cung cấp thành công! Đã lưu dữ liệu.");
    }

    void deleteSupplier() {
        Supplier current = requireSupplier();
        for (String row : session.getStockEvents()) {
            String[] fields = row.split("\\|", -1);
            if ((fields.length == 4 && fields[0].equals("SOURCE") && fields[2].equalsIgnoreCase(current.getId()))
                    || (fields.length == 8 && fields[0].equals("RECEIPT") && fields[5].equalsIgnoreCase(current.getId())))
                throw new IllegalStateException("Không thể xóa nhà cung cấp đã có nguồn cung hoặc nhật ký nhập hàng.");
        }
        if (!input.read("Xóa " + current.getId() + " - " + current.getName() + "? Gõ DONGY: ").equals("DONGY")) {
            System.out.println("Đã hủy thao tác.");
            return;
        }
        session.change(() -> {
            if (!session.getSuppliers().delete(current.getId()))
                throw new IllegalStateException("Không tìm thấy nhà cung cấp.");
        });
        System.out.println("Xóa nhà cung cấp thành công! Đã lưu dữ liệu.");
    }

    void listSuppliers() {
        var suppliers = session.getSuppliers().getAll();
        if (suppliers.isEmpty()) System.out.println("Chưa có nhà cung cấp.");
        else {
            suppliers.forEach(System.out::println);
            System.out.println("Tổng số nhà cung cấp: " + suppliers.size());
        }
    }

    private Supplier requireSupplier() {
        String id = input.readExistingCode("NCC", "Mã nhà cung cấp: ");
        Supplier supplier = session.getSuppliers().findById(id);
        if (supplier == null) throw new IllegalArgumentException("Không tìm thấy nhà cung cấp: " + id);
        return supplier;
    }

    private Supplier readSupplier(String id) {
        String name = input.read("Tên nhà cung cấp: ");
        String phone = input.readPhone("Số điện thoại (10 chữ số, bắt đầu bằng 0): ");
        return new Supplier(id, name, phone);
    }
}
