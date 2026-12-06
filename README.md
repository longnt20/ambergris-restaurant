# Ambergris — hệ thống quản lý nhà hàng hải sản

Ứng dụng nội bộ chạy trên Java 21, Spring Boot 4.0.10, Spring MVC, Thymeleaf, Spring JDBC và Oracle 26ai. Giao diện dùng tiếng Việt và tông màu thương hiệu Ambergris. Mã nguồn hiện nằm trong package com.ambergris.ambergris.

## Chạy dự án

1. Khởi động Oracle với schema NHHS_USER.
2. Cấu hình URL và username trong src/main/resources/application.properties. Thuộc tính password dùng biến môi trường DB_PASSWORD; không đưa mật khẩu vào tài liệu hoặc commit công khai.
3. Trên Windows, chạy .\run-local.ps1. Script lấy DB_PASSWORD đã lưu ở phạm vi User, nạp vào tiến trình hiện tại rồi khởi động Spring Boot. Nếu chạy Maven trong terminal đã mở trước khi đặt biến, cần nạp biến này vào phiên terminal hoặc mở terminal mới.
4. Mở http://localhost:8080/login và dùng tài khoản APP_USERS có mật khẩu BCrypt, nhân viên liên kết đang hoạt động và vai trò hợp lệ.

## Đặt lại mật khẩu đăng nhập lần đầu

Audit ngày 06/12/2026 xác nhận `admin01`, `waiter01`, `cashier01` có hash BCrypt đúng dạng; `manager01` (và `waiter02` nếu dùng) cần đặt lại trước demo. Trên máy quản trị đã cấu hình DB_PASSWORD, chạy .\reset-account-password.ps1 cho từng tài khoản cần dùng. Nhập mật khẩu mới dài 12–128 ký tự hai lần theo lời nhắc. Mật khẩu được nhập ở chế độ ẩn và chỉ hash BCrypt được lưu vào APP_USERS. Sau khi lệnh hoàn tất, chạy .\run-local.ps1 rồi đăng nhập bằng tài khoản và mật khẩu mới.

Lệnh này chỉ cập nhật tài khoản được chọn khi người quản trị chủ động chạy script; không có endpoint HTTP để đặt lại mật khẩu. Các bài kiểm tra tích hợp dùng transaction rollback và không thay đổi mật khẩu tài khoản thật.

## Chức năng đã triển khai

- Trang đăng nhập bằng Spring Security, BCrypt, CSRF và kiểm tra vai trò từ APP_USERS cùng trạng thái EMPLOYEES. Trang đăng ký nội bộ mới là biểu mẫu tham khảo; chưa có quy trình cấp tài khoản hoặc mã mời an toàn.
- API chẩn đoán `/api/test-db` mặc định tắt; chỉ bật khi chủ động chạy ứng dụng với Spring profile `demo` và đăng nhập bằng ADMIN/MANAGER. Không bật profile này khi bàn giao.
- Dashboard và các trang phân hệ đọc dữ liệu Oracle, tìm kiếm, phân trang. Mật khẩu, hash, token và lương không được hiển thị trong bảng chung. Quản trị viên và quản lý có quyền xem nhân viên, tài khoản, báo cáo; thu ngân có quyền xem hóa đơn.
- Danh mục món, món ăn và khách hàng: thêm, sửa, kích hoạt, ngừng hoạt động với xác thực dữ liệu và ràng buộc quyền tại backend.
- Đặt bàn: thêm, sửa, xác nhận, hủy; chọn nhiều bàn, kiểm tra sức chứa, bàn đang phục vụ và khoảng thời gian trùng trong transaction. Chỉ đặt bàn đang chờ hoặc đã xác nhận mới có thể sửa.
- Sơ đồ bàn phân biệt bàn trống, đang phục vụ, có đặt chỗ hiện tại và bàn ngừng sử dụng theo dữ liệu Oracle. Có thể mở biểu mẫu đặt bàn từ thẻ bàn.
- Phiên phục vụ: nhận khách vãng lai hoặc từ đặt bàn đã xác nhận, khóa bàn để tránh chiếm trùng, xem chi tiết và đóng phiên sau khi hóa đơn đã thanh toán đủ.
- Gọi món POS theo phiên: lọc thực đơn còn bán, nhập số lượng theo suất hoặc kg, ghi chú và gửi nhiều đợt. Server lấy giá/tên/đơn vị trực tiếp từ Oracle, lưu snapshot trong transaction, kiểm soát trạng thái món và hủy lượt chưa chế biến.
- Hóa đơn: lập một hóa đơn cho phiên sau khi các món chưa hủy đã phục vụ, nhập số tiền giảm giá/thuế/phí, xem chi tiết và in. Thu ngân có thể ghi nhiều khoản tiền mặt hoặc chuyển khoản; khi thu đủ, backend đóng phiên và giải phóng bàn trong cùng transaction. Không tự áp dụng tỷ lệ thuế/giảm giá từ mẫu thiết kế Stitch.
- Báo cáo theo khoảng ngày: doanh thu từ các khoản thanh toán SUCCESS, số hóa đơn duy nhất, số giao dịch, trung bình đã thu trên mỗi hóa đơn, món bán chạy và biểu đồ Chart.js. Chart.js và Bootstrap 5 được lưu cục bộ cùng giấy phép.
- Giao diện responsive có sidebar, header, biểu mẫu, thông báo, trạng thái rỗng và trang lỗi. Bootstrap Icons được lưu cục bộ cùng giấy phép. Hình trang đăng nhập là minh họa được tạo riêng cho dự án.

## Chưa hoàn thiện

Chưa có CRUD bàn/nhân viên/tài khoản và quy trình đăng ký tài khoản. Luồng phiên → POS → hóa đơn → thanh toán cần được nghiệm thu trực tiếp bằng các tài khoản demo trên ứng dụng chạy thật.

Kết nối JDBC đến Oracle hoạt động khi tiến trình Java nhận DB_PASSWORD từ biến môi trường User. Các service đọc dữ liệu, CRUD danh mục/món/khách hàng và đặt bàn đã được kiểm tra trên database thật bằng transaction rollback. Nếu vẫn gặp ORA-01017 trong IDE hoặc terminal cũ, hãy khởi động lại tiến trình sau khi nạp biến môi trường.

Backend chỉ chấp nhận BCrypt. Hãy dùng reset-account-password.ps1 cho tài khoản demo chưa đạt, chạy lại audit trong ORACLE_SCHEMA_AUDIT.md và thử đăng nhập thật; không gửi mật khẩu qua chat hoặc lưu dạng rõ trong repository. Dự án không sửa schema Oracle.

## Kiểm tra

Chạy .\mvnw.cmd test cho bộ kiểm tra không phụ thuộc Oracle. Bộ kiểm tra gồm render trang, phân quyền, CSRF và cấu hình xác thực.

Để chạy tích hợp Oracle trong terminal hiện tại, trước hết nạp biến User bằng $env:DB_PASSWORD = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User'), sau đó chạy .\mvnw.cmd '-Dtest=OracleIntegrationTests,SessionConcurrencyOracleTests,OrderOracleIntegrationTests,BillOracleIntegrationTests' '-Dambergris.oracle.it=true' test. Các bài kiểm tra ghi trong `OracleIntegrationTests` chạy trong transaction và được rollback; bài kiểm tra đồng thời, POS và thanh toán tạo dữ liệu tạm rồi xóa đúng các bản ghi đó. Oracle vẫn có thể tăng bộ đếm identity. Bài kiểm tra đăng nhập dùng hash BCrypt tạm và được rollback.

Chi tiết phân hệ và các yêu cầu còn lại nằm trong AMBERGRIS_MODULES.md và TASTE_SKILL.md.
