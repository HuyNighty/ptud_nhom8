# Quản lý phòng khám nha khoa — Nhóm 8

Ứng dụng desktop cho môn Phát triển ứng dụng, dùng Java 21, Swing, JDBC, Microsoft SQL Server và Maven Wrapper.

## Phân hệ

| Phân hệ | Chức năng |
| --- | --- |
| Quản trị và nhân sự | Tài khoản, phân quyền theo vai trò, nhật ký, hồ sơ nhân viên, lịch làm việc, phân công nhiệm vụ, bàn giao ca và đánh giá theo tháng. |
| Bệnh nhân và lịch hẹn | Hồ sơ bệnh án, đặt lịch 30/60/90 phút, xác nhận, đổi hoặc hủy lịch, check-in, tiếp nhận có hoặc không có hẹn. |
| Khám và điều trị | Phiếu khám, chẩn đoán, kê và in đơn thuốc, kế hoạch điều trị, ghi nhận đồng ý và giá đã chốt, kết quả điều trị, lịch tái khám. |
| Kho | Danh mục thuốc, vật tư, nhà cung cấp và lô hàng, nhập/xuất kho, cấp phát theo FEFO, kiểm kê, trả nhà cung cấp và hộp cấp cứu. |
| Tài chính và tổng quan | Danh mục dịch vụ, hóa đơn, thanh toán, công nợ, duyệt hủy hóa đơn, điều chỉnh khoản thu, báo cáo doanh thu và màn hình tổng quan. |

## Cấu trúc

```text
src/main/java/com/quanlynhakhoa/
├── App.java
├── config/ và security/       # Cấu hình, xác thực, phân quyền
├── view/ và controller/       # Giao diện Swing và điều khiển
├── service/ và dao/           # Nghiệp vụ và truy cập SQL Server
└── entity/, enums/ và model/  # Dữ liệu và mô hình
src/test/java/                 # Mã kiểm thử
sql/bootstrap/                 # Migration V1–V14
sql/dev/                       # SQL grants cho môi trường dev
scripts/                       # Cài đặt, cập nhật và chạy ứng dụng
docs/                          # Tài liệu đồ án
```

## Cài đặt và chạy trên Windows

Cài JDK 21 và trỏ `JAVA_HOME` đến JDK này. Khởi động SQL Server local, bật TCP/IP trên một cổng cố định và bật SQL Authentication. Chạy các lệnh PowerShell từ thư mục gốc dự án.

**Cài mới** khi checkout chưa có `.n08-dev.local.properties`. Dùng cổng TCP thực tế của SQL Server.

```powershell
.\scripts\setup-local.ps1 -Port 1433
.\scripts\update-final-integration-dev.ps1 -Check
```

Nhập `CREATE` khi được hỏi để tạo database `N08Dev_…` cô lập. Setup áp dụng V1–V14, cấp quyền SQL cho ứng dụng và tạo cấu hình local. Giữ tệp cấu hình này trên máy.

**Nâng cấp từ V9** khi checkout đã có cấu hình trỏ tới database dev local hiện hữu.

```powershell
.\scripts\update-final-integration-dev.ps1 -Apply
.\scripts\update-final-integration-dev.ps1 -Check
```

`-Apply` áp dụng các migration còn thiếu theo thứ tự V10–V14 và cấp lại quyền SQL. Khi chạy lại trên V14, script bỏ qua các migration đã có. `-Check` kiểm tra schema và grants bằng kết nối ứng dụng.

**Khởi động Swing**

```powershell
.\mvnw.cmd -q compile exec:java
```

## Giới hạn nghiệp vụ

- Đơn thuốc dành cho bệnh nhân mua ngoài. Giá trị đơn thuốc không được cộng vào hóa đơn mới, và kho nội bộ chỉ giảm tồn khi thực hiện xuất kho.
- Lịch hẹn chưa có quy trình đánh dấu vắng hẹn riêng. Việc xếp lịch chưa hỗ trợ sao chép lịch tuần trước.
- Quyền ứng dụng được xác định theo vai trò cố định.
