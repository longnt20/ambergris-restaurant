# Giai đoạn 5 — Tài khoản và bảo mật đã tách Repository

Ngày kiểm tra: 06/12/2026. Kết quả các giai đoạn 0–4 nằm trong các file `REFACTOR_PHASE_*_RESULT.md` và baseline giai đoạn 0.

## Phạm vi

| Lớp | Repository | Quy tắc giữ ở Service/Controller |
|---|---|---|
| `AccountService` | `AccountRepository` | Danh sách vai trò, khóa ADMIN trước thay đổi, ADMIN cuối cùng, tài khoản đang sử dụng, token lời mời HMAC, hiệu lực/một lần dùng, BCrypt và `@Transactional` |
| `AccountStateService` | `AccountAuthRepository` | So khớp hash, trạng thái tài khoản/nhân viên và quyền trong phiên hiện tại; từ chối phiên nếu Oracle không đọc được |
| `AccountPasswordResetService` | `AccountAuthRepository` | Kiểm tra tên đăng nhập/mật khẩu, BCrypt và `@Transactional` |
| `OracleUserDetailsService` | `AccountAuthRepository` | Chọn tên cột schema hợp lệ, kiểm tra vai trò, hash BCrypt, trạng thái tài khoản/nhân viên; không tạo tài khoản dự phòng |
| `DatabaseTestController` | `DatabaseDiagnosticRepository` | Giữ nguyên JSON, route `/api/test-db` và profile `demo`; truy vấn Oracle chuyển vào repository chỉ có ở profile `demo` |

Các tên cột động của luồng đăng nhập được chọn từ danh sách cột Oracle và tập tên cột cho phép; repository kiểm tra định dạng identifier trước khi ghép SQL. Thứ tự khóa ADMIN, khóa tài khoản, kiểm tra ADMIN cuối cùng và cập nhật giữ nguyên. Không thay đổi `SecurityConfig`, role của route, CSRF, schema hoặc cách lưu secret. Test unit của `OracleUserDetailsService` được cập nhật để khởi tạo repository mới.

## Kiểm tra

| Cổng kiểm tra | Kết quả |
|---|---|
| `.\mvnw.cmd -q -DskipTests compile` | Đạt |
| `.\mvnw.cmd -q test` | Đạt, exit code 0; gồm 2 bài `OracleUserDetailsServiceTests`, kiểm tra quyền/CSRF MVC và profile `demo` |
| Oracle opt-in: 7 lớp tích hợp của kế hoạch và 2 lớp M12 | 20/20 đạt, exit code 0; gồm lời mời một lần dùng, kích hoạt, đổi vai trò, khóa tài khoản, reset mật khẩu và vô hiệu phiên cũ |
| Rà soát mã | Bốn service tài khoản/xác thực và `DatabaseTestController` không còn `JdbcTemplate` hoặc câu SQL |

Các test Oracle dùng fixture tạm và rollback/dọn sau khi chạy. Không đổi giao diện nên không chạy so sánh ảnh Chrome. Giai đoạn 6 tiếp tục chuẩn hóa exception chung và dọn mã còn lại.
