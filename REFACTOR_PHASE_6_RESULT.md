# Giai đoạn 6 — Exception chung và dọn mã

Ngày kiểm tra: 07/12/2026. Tiếp nối các giai đoạn 0–5 của `REFACTOR_SERVICE_REPOSITORY_PLAN.md`.

## Thay đổi

- Thêm `BusinessConflictException` với `code` ổn định và `field` tùy chọn. Các lỗi xung đột hiện có của tài khoản, nhân viên, bàn, khách hàng, đặt bàn, phiên, gọi món và hóa đơn kế thừa kiểu này; giữ subtype cũ để các form, redirect và test hiện tại tiếp tục hoạt động. Danh mục có thêm lỗi xung đột riêng khi trùng tên hoặc còn món đang kinh doanh.
- Thêm `ResourceNotFoundException` cho ID không tồn tại. `MvcExceptionHandler` trả 404 bằng `error/404`; lỗi `DataAccessException` chưa được xử lý trả 500 bằng `error/500` và ghi nguyên nhân vào log server. Không đưa SQL hoặc thông tin kết nối vào HTML.
- Trong profile `demo`, lỗi DB của `/api/test-db` được xử lý riêng bằng JSON 500; route này vẫn giữ phân quyền hiện tại. Advice MVC không bắt lỗi của endpoint JSON.
- Service nhận diện các unique constraint Oracle đã biết bằng mã lỗi Oracle 1 và tên constraint, rồi trả lỗi nghiệp vụ phù hợp cho form. Các trường hợp đã ánh xạ gồm danh mục, số bàn, liên hệ khách/nhân viên, tài khoản, phiên theo đặt bàn, hóa đơn theo phiên và mã giao dịch thanh toán. Lỗi constraint khác vẫn được ném tiếp; các catch form cũ được giữ để bảo toàn thông báo nhập liệu hiện có.
- Xóa import HTTP 404 dư khỏi service; không thêm `JdbcTemplate` hoặc SQL vào service/controller, không đổi schema, route, vai trò hoặc CSRF.

## Kiểm tra

| Cổng kiểm tra | Kết quả |
|---|---|
| `.\mvnw.cmd test` | 62 test; 0 lỗi, 27 test opt-in được bỏ qua |
| 7 lớp Oracle trong kế hoạch | 18/18 đạt |
| 2 lớp M12 Oracle | 2/2 đạt |
| 2 lớp Chrome/Oracle | 2/2 đạt; ảnh ở `target/visual-qa/m12-browser` và `target/visual-qa/table-map` |
| Test mới | Kiểm tra 404/500 MVC không lộ SQL, lỗi chẩn đoán vẫn là JSON, và chỉ nhận diện đúng unique constraint có tên |
| Rà soát mã | `git diff --check` đạt; không còn `JdbcTemplate` hay câu SQL trong service/controller |

Các test Oracle và Chrome dùng `DB_PASSWORD` lấy từ biến môi trường của người dùng. Không ghi mật khẩu vào repository. Các ảnh và log kiểm tra trong `target/` không được đưa vào commit.
