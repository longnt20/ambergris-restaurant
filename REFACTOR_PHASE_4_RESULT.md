# Giai đoạn 4 — Gọi món, hóa đơn và thanh toán đã tách Repository

Ngày kiểm tra: 06/12/2026. Kết quả các giai đoạn trước ở `REFACTOR_PHASE_0_BASELINE.md` đến `REFACTOR_PHASE_3_RESULT.md`.

## Phạm vi

| Service | Repository mới | Quy tắc giữ ở Service |
|---|---|---|
| `OrderService` | `OrderRepository` | Quyền nhân viên/bếp, số lượng kg hoặc suất, snapshot giá, phép tính `BigDecimal`, chuyển trạng thái món và lượt gọi, `@Transactional` |
| `BillService` | `BillRepository`, `PaymentRepository` | Điều kiện phát hành, tạm tính/thuế/giảm giá/phí, số tiền còn lại, phương thức thu, mã tham chiếu/idempotency, thời điểm đóng phiên, `@Transactional` |

SQL và thứ tự khóa phiên → order/item hoặc phiên → hóa đơn được giữ nguyên. Giá món được khóa và đọc từ Oracle lúc gửi bếp; hóa đơn cộng từ snapshot của các món chưa hủy. Thanh toán kiểm tra mã tham chiếu và tiền đã thu trong cùng transaction trước khi ghi. Repository chỉ thực hiện SQL và ánh xạ dữ liệu; service quyết định trạng thái hóa đơn và kiểm tra nghiệp vụ. Không đổi schema, endpoint, view, role hoặc CSRF.

## Kiểm tra

| Cổng kiểm tra | Kết quả |
|---|---|
| Biên dịch và `.\mvnw.cmd -q test` | Đạt, exit code 0 |
| Bộ Oracle tích hợp gồm 7 lớp trong kế hoạch và 2 lớp M12 | 20/20 đạt, exit code 0 |
| `BillOracleIntegrationTests` | 2/2 đạt: phát hành một lần, loại món đã hủy, thanh toán cuối cùng đồng thời chỉ một lần thành công, rollback khi đóng phiên thất bại |
| `OrderOracleIntegrationTests` và `OracleIntegrationTests` | 10/10 đạt: gọi món, chuyển trạng thái và luồng phục vụ với Oracle |
| Rà soát mã | `OrderService` và `BillService` không còn `JdbcTemplate` hoặc SQL; transaction vẫn ở các use case ghi |

Test Oracle dùng fixture tạm và rollback/dọn sau khi chạy. Không đổi HTML/CSS nên không chạy so sánh ảnh Chrome. Giai đoạn 5 tiếp tục với tài khoản, xác thực và truy vấn chẩn đoán; xử lý exception chung ở giai đoạn 6.
