# Giai đoạn 3 — Đặt bàn và phiên phục vụ đã tách Repository

Ngày kiểm tra: 06/12/2026. Baseline và kết quả các giai đoạn trước ở `REFACTOR_PHASE_0_BASELINE.md`, `REFACTOR_PHASE_1_RESULT.md`, `REFACTOR_PHASE_2_RESULT.md`.

## Phạm vi

| Service | Repository mới | Quy tắc còn ở Service |
|---|---|---|
| `ReservationService` | `ReservationRepository` | Chuẩn hóa bộ lọc; kiểm tra thời gian, bàn trùng, sức chứa, khách đang hoạt động, lịch trùng và phiên đang phục vụ; chuyển trạng thái; `@Transactional`, lỗi 404/xung đột |
| `SessionService` | `SessionRepository` | Kiểm tra nhân viên và quyền giao việc, đặt bàn đã xác nhận, số khách/sức chứa, bàn đang chiếm hoặc đã đặt; đóng phiên khi hóa đơn và thanh toán hợp lệ; `@Transactional`, lỗi 404/xung đột |

Giữ nguyên thứ tự thao tác trong transaction: đặt bàn khóa trạng thái đặt bàn khi sửa hoặc đổi trạng thái, sau đó khóa các bàn theo `TABLE_ID` trước khi kiểm tra lịch; nhận khách khóa đặt bàn (nếu có), khóa các bàn theo ID, kiểm tra phiên/lịch rồi mới tạo phiên, gắn bàn và đổi trạng thái đặt bàn. Đóng phiên khóa phiên, khóa hóa đơn, đối chiếu tiền đã thu, rồi mới cập nhật phiên và đặt bàn. Các câu SQL, tham số bind và thứ tự sắp xếp giữ nguyên. Repository dùng Spring JDBC và `GeneratedKeyHolder`; không đổi schema, route, view, role, CSRF hoặc hợp đồng public của service.

## Kiểm tra

| Cổng kiểm tra | Kết quả |
|---|---|
| `.\mvnw.cmd -q -DskipTests compile` và `.\mvnw.cmd -q test` | Đạt, exit code 0; bộ test mặc định gồm 28 bài `AdminPagesTests` kiểm tra role, CSRF và form |
| `OracleIntegrationTests` sau khi tách đặt bàn | 9/9 đạt; có tạo/sửa/xác nhận/hủy đặt bàn, lịch trùng và rollback |
| Bộ 7 lớp Oracle tích hợp trong kế hoạch | 18/18 đạt, gồm `SessionConcurrencyOracleTests` xác nhận hai yêu cầu đồng thời không thể chiếm cùng một bàn; kiểm tra cả đơn hàng/hóa đơn dùng phiên phục vụ |
| `M12WebFlowOracleTests`, `M12OracleEvidenceTests` | 2/2 đạt; luồng MVC/CSRF/Oracle và đối chiếu dữ liệu |
| Rà soát mã | `ReservationService` và `SessionService` không còn `JdbcTemplate` hoặc câu SQL; `@Transactional` vẫn ở các use case ghi |

Các fixture Oracle trong test được rollback hoặc dọn sau khi chạy. Giai đoạn này không đổi HTML/CSS nên không chạy lại kiểm tra ảnh Chrome. Giai đoạn 4 tiếp tục với đơn hàng, hóa đơn và thanh toán; exception chung ở giai đoạn 6.
