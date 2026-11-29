package bookstore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class BookList {
    public static final int MAX_BOOK_QUANTITY = 10_000;
    private Book[] books;
    private int size;

    public BookList() { books = new Book[4]; }

    public void replaceAll(Book[] values) {
        books = Arrays.copyOf(values, Math.max(4, values.length), Book[].class);
        size = values.length;
    }

    public void add(Book book) {
        if (book == null) throw new IllegalArgumentException("Dữ liệu không được null.");
        if (findById(book.getId()) != null) {
            throw new IllegalArgumentException("Mã đã tồn tại: " + book.getId());
        }
        if (size == books.length) books = Arrays.copyOf(books, books.length * 2);
        books[size++] = book;
    }

    public List<Book> getAll() {
        return new ArrayList<>(Arrays.asList(Arrays.copyOf(books, size)));
    }

    public Book findById(String id) {
        for (int i = 0; i < size; i++) {
            if (books[i].hasId(id)) return books[i];
        }
        return null;
    }

    public boolean delete(String id) {
        Book book = findById(id);
        if (book == null) return false;
        for (int i = 0; i < size; i++) {
            if (books[i] == book) {
                for (int j = i; j < size - 1; j++) books[j] = books[j + 1];
                books[--size] = null;
                return true;
            }
        }
        return false;
    }
    public boolean addBook(Book book) {
        AccountList.require(AccountList.Permission.MANAGE_BOOKS);
        if (book == null) return false;
        if (findById(book.getId()) != null) return false;
        if (!Double.isFinite(book.getPrice()) || book.getPrice() <= 0
                || book.getQuantity() < 0 || book.getQuantity() > MAX_BOOK_QUANTITY
                || book.getCategory().equals("Chưa phân loại")) return false;
        add(book);
        return true;
    }

    public List<Book> getBooks() {
        AccountList.require(AccountList.Permission.READ_BOOKS);
        return getAll();
    }

    public Book findBook(String id) {
        AccountList.require(AccountList.Permission.READ_BOOKS);
        return findById(id);
    }

    public boolean deleteBook(String id, InvoiceList invoices) {
        AccountList.require(AccountList.Permission.MANAGE_BOOKS);
        if (invoices != null && id != null) {
            for (Invoice invoice : invoices.getAll())
                for (var detail : invoice.getDetails())
                    if (detail.getBookId().equalsIgnoreCase(id.trim()))
                        throw new IllegalStateException("Không thể xóa sách vì đã phát sinh giao dịch.");
        }
        return delete(id);
    }

    public void updateBook(Book replacement) {
        AccountList.require(AccountList.Permission.MANAGE_BOOKS);
        Book current = findBook(replacement.getId());
        if (current == null) throw new IllegalArgumentException("Không tìm thấy sách: " + replacement.getId());
        replacement.setQuantity(current.getQuantity());
        for (int i = 0; i < size; i++) if (books[i] == current) {
            books[i] = replacement;
            return;
        }
    }

    public boolean updateBook(String id, String title, String author,
                              double price, int quantity) {
        AccountList.require(AccountList.Permission.MANAGE_BOOKS);
        Book book = findById(id);
        if (book == null || !Double.isFinite(price) || price <= book.getPurchasePrice()
                || quantity < 0 || quantity > MAX_BOOK_QUANTITY
                || !validText(title) || !validText(author)) return false;

        book.setTitle(title);
        book.setAuthor(author);
        book.setPrice(price);
        book.setQuantity(quantity);
        return true;
    }

    public java.util.Map<String, Integer> countByCategory() {
        AccountList.require(AccountList.Permission.READ_BOOKS);
        var counts = new java.util.LinkedHashMap<String, Integer>();
        for (int i = 0; i < size; i++) counts.merge(books[i].getCategory(), 1, Integer::sum);
        return counts;
    }

    public Book[] search(String keyword) {
        AccountList.require(AccountList.Permission.READ_BOOKS);
        String key = keyword.trim().toLowerCase(java.util.Locale.ROOT);
        return getAll().stream().filter(b -> (b.getId() + " " + b.getTitle() + " " + b.getAuthor())
                .toLowerCase(java.util.Locale.ROOT).contains(key)).toArray(Book[]::new);
    }
    public Book[] filterCategory(String category) {
        AccountList.require(AccountList.Permission.READ_BOOKS);
        return getAll().stream().filter(b -> b.getCategory().equalsIgnoreCase(category.trim())).toArray(Book[]::new);
    }
    public Book[] filterPrice(double min, double max) {
        AccountList.require(AccountList.Permission.READ_BOOKS);
        if (!Double.isFinite(min) || !Double.isFinite(max) || min < 0 || min > max)
            throw new IllegalArgumentException("Khoảng giá không hợp lệ.");
        return getAll().stream().filter(b -> b.getPrice() >= min && b.getPrice() <= max).toArray(Book[]::new);
    }
    public Book[] sorted(int mode) {
        AccountList.require(AccountList.Permission.READ_BOOKS);
        Book[] result = getAll().toArray(new Book[0]);
        java.util.Comparator<Book> comparator = switch (mode) {
            case 1 -> java.util.Comparator.comparing(Book::getTitle, String.CASE_INSENSITIVE_ORDER);
            case 2 -> java.util.Comparator.comparingDouble(Book::getPrice);
            case 3 -> java.util.Comparator.comparingInt(Book::getQuantity);
            default -> throw new IllegalArgumentException("Kiểu sắp xếp không hợp lệ.");
        };
        java.util.Arrays.sort(result, comparator);
        return result;
    }
    public void restock(String id, int amount) {
        AccountList.require(AccountList.Permission.MANAGE_INVENTORY);
        if (amount <= 0) throw new IllegalArgumentException("Số lượng nhập phải lớn hơn 0.");
        Book book = findBook(id);
        if (book == null) throw new IllegalArgumentException("Không tìm thấy sách: " + id);
        if (amount > MAX_BOOK_QUANTITY - book.getQuantity())
            throw new IllegalArgumentException("Tồn kho mỗi đầu sách tối đa 10.000 quyển.");
        try { book.setQuantity(Math.addExact(book.getQuantity(), amount)); }
        catch (ArithmeticException e) { throw new IllegalArgumentException("Tồn kho vượt giới hạn.", e); }
    }
    private boolean validText(String value) {
        return value != null && !value.isBlank() && !value.contains("|")
                && !value.contains("\r") && !value.contains("\n");
    }

    private BookStore session;
    private InputHelper input;

    void bindConsole(BookStore session, InputHelper input) {
        this.session = session;
        this.input = input;
    }


    void addBook() {
        String id = input.readNewCode("S", "Mã sách: ");
        if (this.findBook(id) != null) throw new IllegalArgumentException("Không thể thêm sách: Mã sách đã tồn tại.");
        Book b = readNewBook(id);
        if (b == null) return;
        session.change(() -> {
            session.requireCategory(b);
            if (!this.addBook(b)) throw new IllegalArgumentException("Mã sách đã tồn tại hoặc dữ liệu không hợp lệ.");
        });
        System.out.println("Thêm sách thành công! Đã lưu dữ liệu.");
    }

    void listBooksWithStock() {
        Book[] result = this.getBooks().toArray(new Book[0]);
        InputHelper.books(result);
        System.out.println(result.length == 0 ? "Danh sách sách hiện đang trống." : "Đã hiển thị toàn bộ sách.");
    }

    void findBookForAdmin() {
        while (true) {
            String id = input.readExistingCode("S", "Mã sách (0 để quay lại): ", "0");
            if (id.equals("0")) break;
            Book b = this.findBook(id);
            if (b == null) {
                System.out.println("Sai mã sách: " + id + ". Vui lòng nhập lại.");
                continue;
            }
            InputHelper.books(new Book[] { b });
            System.out.println("Tìm sách theo mã thành công.");
            break;
        }
    }

    Book selectBookForUpdate() {
        String id = input.readExistingCode("S", "Mã sách cần sửa: ");
        Book old = this.findBook(id);
        if (old == null) throw new IllegalArgumentException("Không tìm thấy sách: " + id);
        System.out.println("Hiện tại: " + old);
        return old;
    }

    void updateBook(Book old, int field) {
        Book updated = readBookUpdate(old, field);
        if (updated == null) return;
        if (!updated.getId().equals(old.getId())) session.renameBook(old.getId(), updated);
        else session.change(() -> { session.requireCategory(updated); this.updateBook(updated); });
        System.out.println("Cập nhật thông tin sách thành công! Đã lưu dữ liệu.");
    }

    void deleteBook() {
        String id = input.readExistingCode("S", "Mã sách cần xóa: ");
        session.change(() -> session.deleteBook(id));
        System.out.println("Xóa sách thành công! Đã lưu dữ liệu.");
    }

    void addBooks() {
        int count = input.readInt("Số lượng sách cần thêm (1..1000): ");
        if (count < 1 || count > 1000)
            throw new IllegalArgumentException("Số lượng sách phải trong 1..1000.");
        Book[] batch = new Book[count];
        for (int i = 0; i < count; i++) {
            System.out.println("Sách thứ " + (i + 1) + "/" + count);
            String id = input.readNewCode("S", "Mã sách: ");
            if (this.findBook(id) != null)
                throw new IllegalArgumentException("Không thể thêm danh sách: mã sách " + id + " đã tồn tại.");
            batch[i] = readNewBook(id);
            if (batch[i] == null) { System.out.println("Đã hủy thêm danh sách sách."); return; }
        }
        session.change(() -> {
            for (Book book : batch) {
                session.requireCategory(book);
                if (!this.addBook(book))
                    throw new IllegalArgumentException("Không thể thêm sách " + book.getId() + ".");
            }
        });
        System.out.println("Đã thêm " + count + " sách thành công. Đã lưu dữ liệu.");
    }

    void printCategoryCounts() {
        this.countByCategory().forEach((category, count) ->
                System.out.printf("%s: %d đầu sách%n", category, count));
    }

    void sortBooks() {
        InputHelper.books(this.sorted(input.readInt(
                "Chọn tiêu chí sắp xếp (1 - Tên sách A-Z, 2 - Giá bán tăng dần, 3 - Số lượng tồn kho tăng dần): ")));
    }

    void showBooks() {
        System.out.printf("%-8s %-25s %-20s %-20s %10s %6s%n",
                "Mã", "Tên sách", "Tác giả", "Thể loại", "Giá", "SL");
        for (Book book : this.getBooks())
            System.out.println(book);
    }

    void findBook() {
        while (true) {
            String id = input.readExistingCode("S", "Nhập mã sách (0 để quay lại): ", "0");
            if (id.equals("0")) return;
            Book book = this.findBook(id);
            if (book != null) {
                System.out.println(book);
                return;
            }
            System.out.println("Sai mã sách: " + id + ". Vui lòng nhập lại.");
        }
    }

    void searchBooks() {
        while (true) {
            String keyword = input.read("Tên hoặc từ khóa (0 để quay lại): ");
            if (keyword.equals("0")) return;
            if (keyword.isBlank()) { System.out.println("Vui lòng nhập tên hoặc từ khóa."); continue; }
            Book[] result = this.search(keyword);
            if (result.length > 0) {
                InputHelper.books(result);
                System.out.println("Tìm kiếm thành công: " + result.length + " sách.");
                return;
            }
            System.out.println("Không có sách khớp với từ khóa. Vui lòng nhập lại.");
        }
    }
    void filterPriceInteractive() {
        while (true) {
            double min = input.readDouble("Giá thấp nhất (-1 để quay lại): ");
            if (min == -1) return;
            double max = input.readDouble("Giá cao nhất: ");
            try {
                Book[] result = this.filterPrice(min, max);
                if (result.length == 0) {
                    System.out.println("Không có sách trong khoảng giá đã chọn. Vui lòng nhập lại.");
                    continue;
                }
                InputHelper.books(result);
                System.out.println("Lọc khoảng giá thành công: " + result.length + " sách.");
                return;
            } catch (IllegalArgumentException error) {
                System.out.println(error.getMessage() + " Vui lòng nhập lại.");
            }
        }
    }

    private Book readNewBook(String id) {
        String title = input.read("Tên sách: ");
        String author = input.read("Tác giả: ");
        double cost;
        while (true) {
            cost = input.readDouble("Giá nhập (VNĐ, 0 nếu chưa có): ");
            if (cost >= 0) break;
            System.out.println("Giá nhập không được âm. Vui lòng nhập lại.");
        }
        double price;
        while (true) {
            price = input.readDouble("Giá bán (VNĐ, phải lớn hơn giá nhập): ");
            if (price > cost) break;
            System.out.println("Giá bán phải lớn hơn giá nhập. Vui lòng nhập lại.");
        }
        int quantity;
        while (true) {
            quantity = input.readInt("Số sách cần thêm vào kho (0..10.000 quyển): ");
            if (quantity >= 0 && quantity <= MAX_BOOK_QUANTITY) break;
            System.out.println("Mỗi đầu sách chỉ được thêm tối đa 10.000 quyển. Vui lòng nhập lại.");
        }
        String category = chooseCategory();
        if (category == null) { System.out.println("Đã hủy thêm sách."); return null; }
        return Book.create(id, title, author, category, cost, price, quantity);
    }
    private Book readBookUpdate(Book old, int field) {
        String id = old.getId(), title = old.getTitle(), author = old.getAuthor(), category = old.getCategory();
        double cost = old.getPurchasePrice(), price = old.getPrice();
        switch (field) {
            case 0 -> { return null; }
            case 1 -> title = input.read("Tên sách mới: ");
            case 2 -> author = input.read("Tác giả mới: ");
            case 3 -> {
                category = chooseCategory();
                if (category == null) return null;
            }
            case 4 -> {
                while (true) {
                    cost = input.readDouble("Giá nhập mới: ");
                    if (cost >= 0 && cost < price) break;
                    System.out.println("Giá nhập phải không âm và nhỏ hơn giá bán. Vui lòng nhập lại.");
                }
            }
            case 5 -> {
                while (true) {
                    price = input.readDouble("Giá bán mới: ");
                    if (price > cost) break;
                    System.out.println("Giá bán phải lớn hơn giá nhập. Vui lòng nhập lại.");
                }
            }
            case 6 -> id = input.readNewCode("S", "Mã sách mới: ");
            default -> throw new IllegalArgumentException("Lựa chọn không hợp lệ.");
        }
        if (category.equals("Chưa phân loại")) {
            System.out.println("Sách này chưa có thể loại. Vui lòng chọn thể loại trước khi lưu.");
            category = chooseCategory();
            if (category == null) return null;
        }
        if (field != 4 && field != 5 && price <= cost) {
            Book unchangedPrices = Book.restore(id, title, author, category, price, old.getQuantity());
            unchangedPrices.restorePurchasePrice(cost);
            return unchangedPrices;
        }
        return Book.create(id, title, author, category, cost, price, old.getQuantity());
    }
    private String chooseCategory() {
        while (true) {
            var categories = session.getCategories();
            System.out.println("0. Hủy chọn thể loại");
            for (int i = 0; i < categories.size(); i++) System.out.println((i + 1) + ". " + categories.get(i));
            System.out.println((categories.size() + 1) + ". Thêm thể loại mới");
            int choice = input.readInt("Chọn thể loại: ");
            if (choice == 0) return null;
            if (choice >= 1 && choice <= categories.size()) return categories.get(choice - 1);
            if (choice == categories.size() + 1) {
                String name = input.read("Tên thể loại mới: ");
                try {
                    session.addCategory(name);
                    String added = session.getCategories().get(session.getCategories().size() - 1);
                    System.out.println("Thêm thể loại '" + added + "' thành công.");
                    return added;
                } catch (IllegalArgumentException | IllegalStateException error) {
                    System.out.println("Thêm thể loại thất bại: " + error.getMessage());
                    continue;
                }
            }
            System.out.println("Lựa chọn không hợp lệ.");
        }
    }
}
