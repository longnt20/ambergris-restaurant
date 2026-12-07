# Kịch bản demo và bảo vệ Ambergris

Thời lượng dự kiến: 8–10 phút. Chạy trên Oracle `FREEPDB1` và ứng dụng khởi động bằng `run-local.ps1`. Không dùng tài khoản thử nghiệm do JUnit tạo vì test tự xóa dữ liệu sau khi chạy.

## Trước buổi trình bày

1. Chạy `OracleDemoAuditTest` theo README. Tài khoản ADMIN, MANAGER, WAITER, CASHIER dùng trong demo phải có nhân viên liên kết đang hoạt động và hash BCrypt hợp lệ. Người giữ tài khoản tự thử đăng nhập; không đưa mật khẩu vào slide, video hoặc repository. Nếu cần, chạy `reset-account-password.ps1` tương tác.
2. Chọn một bàn `ACTIVE` đang trống, một món bán theo `KG` và một món bán theo `PLATE` còn kinh doanh. Dùng khách hàng mới hoặc bản ghi demo được phép sửa. Không chọn bàn hay dữ liệu đang phục vụ khách thật.
3. Giữ dump Data Pump tại `F:\laragon\backups\ambergris\2026-12-06`. Sao chép thêm ra kho lưu trữ an toàn trước khi thay đổi dữ liệu demo. Kiểm tra `DB_PASSWORD` đã được nạp vào process và mở `/login`.
4. Mở Chrome ở 1280 px, chuẩn bị thêm chế độ 768 và 390 px trong DevTools. Đăng xuất các phiên cũ, kiểm tra cổng 8080 và kết nối Oracle.

## Trình tự thao tác

| Thời gian | Người thao tác | Màn hình / hành động | Điều cần nhìn thấy |
|---|---|---|---|
| 0:00–1:00 | ADMIN | Đăng nhập, mở Dashboard | Thông tin tài khoản, thống kê lấy từ Oracle; không có lỗi phiên. |
| 1:00–2:00 | ADMIN/MANAGER | Đặt bàn cho khách, chọn bàn trống, xác nhận | Đặt bàn `CONFIRMED`; form chặn thiếu trường và bàn trùng. |
| 2:00–3:00 | WAITER hoặc ADMIN | Nhận khách từ đặt bàn, mở phiên phục vụ | Đặt bàn `CHECKED_IN`, phiên `ACTIVE`, bàn chuyển sang đang phục vụ. |
| 3:00–4:30 | WAITER hoặc ADMIN | POS: thêm một món theo kg, một món theo suất; nhập số lượng và gửi bếp | Giá từ Oracle, một lượt gọi món với hai dòng và tổng tạm tính. |
| 4:30–5:30 | Vai trò được phép | Chuyển món qua chế biến → sẵn sàng → đã phục vụ | Trạng thái từng món cập nhật; không lập hóa đơn khi món chưa phục vụ. |
| 5:30–7:00 | CASHIER hoặc ADMIN | Lập hóa đơn, kiểm tra tổng, thu tiền mặt/chuyển khoản, mở view in | Hóa đơn `PAID`, ghi nhận giao dịch `SUCCESS`; phiên vẫn `ACTIVE` đến khi khách rời. |
| 7:00–8:00 | WAITER hoặc ADMIN | Xác nhận khách rời tại phiên, dọn bàn, chọn “Bàn sẵn sàng” trên sơ đồ | Bàn chuyển `CLEANING` rồi `READY`; Dashboard/Báo cáo ghi nhận đúng doanh thu đã thu. |
| 8:00–9:00 | ADMIN | Chuyển viewport 768/390 px; mở bảng, POS, hóa đơn | Nội dung dùng được, điều hướng và nút thao tác vẫn hiển thị. |

## Khi trình diễn lỗi và bảo mật

- Thử bỏ trống một trường bắt buộc ở form đặt bàn; chỉ gửi dữ liệu hợp lệ để không tạo bản ghi rác.
- Thử truy cập `/users` bằng tài khoản không phải ADMIN; server phải từ chối. Một POST thiếu CSRF phải bị chặn. Có test MVC tự động cho hai trường hợp này; không cần ghi thay đổi thật trong buổi demo.
- Không bật Spring profile `demo` khi bàn giao. Endpoint `/api/test-db` mặc định tắt.
- Nếu Oracle không kết nối, dừng phần ghi dữ liệu và kiểm tra `DB_PASSWORD`, container Oracle cùng cổng 1521. Không sửa schema trong lúc bảo vệ.

## Tư liệu trình bày

Từ `target/visual-qa/m12-browser/`, chọn ảnh `login`, `dashboard`, `reservation-form`, `session-detail`, `pos-cart`, `bill-paid`, `tables` ở kích thước 1280 px; dùng ảnh 390 px cho slide responsive. Ảnh có dữ liệu Oracle thật, vì vậy chỉ đưa ra ngoài sau khi xem lại thông tin nhạy cảm. `M12_NGHIEM_THU_BAN_GIAO.md` chứa số liệu và giới hạn đã xác minh để dùng trong báo cáo.

Bản PowerPoint và MP4 tóm tắt từ ảnh Chrome đã được chép vào `F:\laragon\backups\ambergris\2026-12-06\handover`. MP4 dài khoảng 24 giây, dành cho phần mở đầu hoặc dự phòng khi không trình chiếu trực tiếp.

Video nếu cần ghi trực tiếp: quay một lần theo đúng thứ tự 0:00–8:00, tắt thông báo hệ điều hành, không lộ mật khẩu/DB_PASSWORD, và quay lại đoạn thanh toán đến bàn trống không cắt giữa hai trạng thái. Kết thúc bằng Dashboard/Báo cáo; không thay ảnh tĩnh cho bằng chứng thao tác thực tế.
