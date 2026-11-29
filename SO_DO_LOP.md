# Quản lý cửa hàng sách

## Chạy chương trình

Dùng JDK 17 trở lên. Giải nén, mở Windows Command Prompt tại thư mục `BookStoreManagement` chứa `src` và `data`, rồi chạy hai lệnh sau:

```bat
javac -encoding UTF-8 -d out src\bookstore\*.java
java -cp out bookstore.Main --data data/store.txt
```

Trong IDE, đặt `src` làm thư mục mã nguồn và chạy `bookstore.Main`. Tệp tài khoản đi kèm là `data/store.txt.accounts`. Chạy `python tests/regression_console.py` để kiểm tra các luồng chức năng trên bản sao dữ liệu.

## Các lớp và trách nhiệm

Chương trình có **20 class cấp cao nhất và 2 class lồng trong `Book` và 1 interface** trong package `bookstore`. Interface Identifiable được khai báo bên trong BookStore. Mỗi class có constructor. `Main` khởi động chương trình, hiển thị menu theo vai trò và gọi hàm của lớp phụ trách. Ví dụ, chọn **Quản lý sách → Thêm sách** sẽ gọi `BookList.addBook()`. Hàm này nhập thông tin, cập nhật `BookList` qua `BookStore.change()` và lưu qua `StoreFile`.

| Nhóm | Lớp và vai trò |
|---|---|
| Điều hướng | `Main` chứa menu đăng nhập, menu Admin, menu Nhân viên và các menu con. |
| Sách | `BookList` có các hàm thêm, sửa, xóa, tìm, lọc, sắp xếp và thống kê thể loại. `BookList` quản lý `Book[]`. `Book` là lớp cha của `CategorizedBook` và `UnclassifiedBook`. |
| Khách hàng | `CustomerList` xử lý hồ sơ, tìm kiếm và thống kê chi tiêu. `CustomerList` quản lý `Customer[]`. `Customer` lưu thông tin khách hàng. |
| Nhân viên | `EmployeeList` xử lý hồ sơ, tìm kiếm và thống kê chức vụ. `EmployeeList` quản lý `Employee[]`. `Employee` lưu thông tin nhân viên. |
| Nhà cung cấp | `SupplierList` có các hàm xem, thêm, sửa và xóa. `SupplierList` quản lý `Supplier[]`. `Supplier` lưu thông tin nhà cung cấp. |
| Hóa đơn | `InvoiceList` nhập giỏ hàng, xác nhận thanh toán, tìm, lọc và in hóa đơn. `InvoiceList` quản lý `Invoice[]` và xử lý thanh toán. `Invoice` chứa `InvoiceDetail[]`. `InvoiceDetail` lưu tên sách, số lượng và đơn giá tại thời điểm bán. |
| Tài khoản | `AccountList` xử lý luồng đăng nhập, đổi mật khẩu, tạo, sửa, tìm và khóa tài khoản. `AccountList` quản lý `Account[]`, xác thực và kiểm tra quyền. `Account` lưu thông tin tài khoản. |
| Khuyến mãi | `Promotion` kiểm tra mã, hạn dùng, giá trị đơn tối thiểu và tính tiền giảm. `Invoice` lưu mã và số tiền giảm. |
| Tồn kho và doanh thu | `InventoryReport` xử lý nhập hàng, điều chỉnh, cảnh báo và tính giá trị tồn. `SalesReport` lọc và thống kê doanh thu theo thời gian, sách, khách hàng hoặc nhà cung cấp. |
| Dữ liệu và nhập liệu | `BookStore` phối hợp các danh sách và khôi phục trạng thái nếu ghi thất bại. `StoreFile` đọc và ghi các tệp text UTF-8. `InputHelper` chuẩn hóa dữ liệu nhập và định dạng dữ liệu hiển thị. |

## Đối chiếu yêu cầu OOP

| Tiêu chí | Vị trí trong mã nguồn |
|---|---|
| Ít nhất 20 class và có constructor | 20 class cấp cao nhất và 2 class lồng trong `Book`, mỗi class có constructor. |
| Kế thừa, lớp và hàm trừu tượng | `CategorizedBook` và `UnclassifiedBook` kế thừa lớp trừu tượng `Book` và cài đặt `getCategory()`. |
| Đa hình | `BookList.countByCategory()` gọi `getCategory()` qua từng phần tử kiểu `Book` trong `Book[]`. Kết quả lấy từ phương thức của lớp con tương ứng. |
| Mảng đối tượng | Ví dụ `BookList` dùng `Book[]` và mở rộng khi mảng đầy. `Invoice` dùng `InvoiceDetail[]` để chứa các dòng hàng. |
| Đọc và ghi text | `StoreFile` đọc, kiểm tra và lưu dữ liệu cửa hàng cùng tệp tài khoản. |
| Thuộc tính và phương thức static | Ví dụ `StoreFile.FILE_VERSION` và `StoreFile.resolveStoreFile()`. |
| Interface | `Identifiable` quy định `getId()`. Các lớp danh sách tự duyệt mảng và gọi phương thức mặc định `hasId()` để so mã. |
| Điểm có thể trình bày ở mục sáng tạo | Cảnh báo sắp hết hàng theo ngưỡng chỉnh được, nhật ký nhập hàng theo nhà cung cấp và xếp hạng nhà cung cấp theo sách bán. |


## Dùng mã khuyến mãi

1. Đăng nhập và chọn **Lập hóa đơn**. Nhập khách hàng và các sách cần bán.
2. Sau khi chốt giỏ hàng, nhập `GIAM10` tại bước xác nhận. Mã mẫu giảm 10% cho đơn từ 200.000 VNĐ, có hạn đến 31/12/2099.
3. Kiểm tra tiền hàng, tiền giảm và số tiền phải thanh toán, sau đó nhập `OK`. Có thể nhập `OK` ngay để thanh toán theo giá gốc hoặc nhập `HỦY` để hủy giao dịch.

Hóa đơn 250.000 VNĐ dùng mã `GIAM10` được giảm 25.000 VNĐ và thanh toán 225.000 VNĐ. Khi mở lại chương trình, hóa đơn vẫn hiển thị mã, số tiền giảm và số tiền đã trả. Báo cáo doanh thu tính theo số tiền thực thu.
