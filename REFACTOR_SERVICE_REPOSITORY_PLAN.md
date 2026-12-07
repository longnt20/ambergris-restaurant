# Kế hoạch tách Service, Repository và xử lý exception chung

## 1. Mục tiêu và phạm vi

- Giữ Java 21, Spring Boot MVC, Thymeleaf, Spring JDBC (`JdbcTemplate`), Oracle, Spring Security và CSRF. Không chuyển sang JPA, không đổi schema, route, tên form field hoặc giao diện trong đợt refactor.
- Controller nhận HTTP và chuẩn bị view; Service xử lý quy tắc nghiệp vụ và sở hữu transaction; Repository thực hiện SQL và ánh xạ kết quả. DTO tiếp tục nhận/validate dữ liệu form; `model` chỉ chứa kiểu dữ liệu nghiệp vụ thực sự cần dùng.
- Giữ nguyên kết quả quan sát được: mã HTTP, view/redirect, flash message, lỗi gắn với field, quyền của từng vai trò, thứ tự/số trang, số tiền và trạng thái Oracle. Mỗi module được chuyển riêng, kiểm tra xong mới chuyển module kế tiếp.

## 2. Hiện trạng cần xử lý

| Khu vực | Hiện trạng | Hướng tách |
|---|---|---|
| `service` | Hầu hết service dùng `JdbcTemplate` trực tiếp; `ReservationService`, `SessionService`, `OrderService`, `BillService` vừa truy vấn vừa thực thi giao dịch | Chuyển nguyên SQL, tham số bind và `RowMapper` sang repository; giữ kiểm tra nghiệp vụ, thứ tự thao tác và `@Transactional` ở service |
| `repository` | Chưa có lớp | Tạo các repository Spring JDBC theo nhóm dữ liệu; không tạo interface/implementation rỗng chỉ để đủ tầng |
| `model` và `dto` | Form DTO, `record` lồng trong service và một số `Map<String,Object>` | Giữ form DTO; chỉ đưa các bản ghi nghiệp vụ dùng qua nhiều lớp sang `model`. Giữ `Map` cho màn hình tổng quan động nếu chuyển sang kiểu cố định không mang lại lợi ích |
| `exception` | Nhiều `*ConflictException` lồng trong service; controller bắt `DataIntegrityViolationException` và `ResponseStatusException` theo từng chỗ | Chuẩn hóa lỗi nghiệp vụ và 404; chỉ xử lý tập trung lỗi chưa được form xử lý |
| `util` | Trống | Để trống nếu không có hàm dùng chung thực sự; không chuyển logic nghiệp vụ vào đây |
| Controller chẩn đoán | `DatabaseTestController` còn dùng JDBC trực tiếp, chỉ chạy trong profile `demo` | Chuyển truy vấn sang repository chẩn đoán khi hoàn tất các module chính; giữ JSON và phân quyền hiện tại |

## 3. Cấu trúc đích

```text
controller/  HTTP, BindingResult, Model, RedirectAttributes
dto/         Dữ liệu form và Bean Validation
model/       Bản ghi/enum nghiệp vụ được nhiều lớp sử dụng (khi cần)
service/     Use case, kiểm tra quy tắc, @Transactional, chuyển lỗi DB đã biết
repository/  SQL Oracle, khóa FOR UPDATE, bind parameter, RowMapper
exception/   Lỗi nghiệp vụ có mã/field rõ ràng và MVC exception advice
config/      SecurityConfig và cấu hình hiện có
```

Repository được đánh dấu `@Repository` và dùng constructor injection. Service phụ thuộc repository, không phụ thuộc SQL. Không cho repository gọi service hoặc quyết định redirect/thông báo UI. Các câu SQL động của `ModuleReadService` vẫn phải dùng danh sách bảng/cột cho phép và bind tham số.

## 4. Quy tắc giữ chức năng ổn định

1. **Không đổi hợp đồng MVC trong cùng bước tách lớp.** Giữ URL, phương thức GET/POST, view name, tên model attribute (`form`, `successMessage`, `errorMessage`...), cấu trúc phân trang và thông báo người dùng. Chỉ đổi dependency bên trong service.
2. **Giữ transaction tại phương thức use case của service.** Với nhận khách, chiếm bàn, gọi món, phát hành hóa đơn và thanh toán, toàn bộ `SELECT ... FOR UPDATE`, kiểm tra xung đột và ghi dữ liệu phải chạy trên cùng transaction và cùng `DataSource`. Không tách một phần sang transaction mới hoặc `REQUIRES_NEW`.
3. **Giữ phép tính trên server và kiểu số chính xác.** `BigDecimal`, snapshot giá món, số lượng kg, thuế/giảm giá, tiền đã thu và doanh thu báo cáo không được đổi cách làm tròn hoặc nguồn dữ liệu.
4. **Giữ ràng buộc Oracle làm lớp bảo vệ cuối.** Repository truyền tham số bằng `?`, không nối dữ liệu người dùng vào SQL. Service vẫn kiểm tra trước khi ghi, đồng thời xử lý unique/FK/check và tranh chấp đồng thời theo hành vi hiện tại.
5. **Không làm thay đổi SecurityConfig.** Giữ role của từng route, login, vô hiệu phiên khi tài khoản đổi trạng thái/mật khẩu, CSRF cho POST và profile `demo` của `/api/test-db`.
6. **Không đưa lỗi SQL ra giao diện.** Repository không tạo thông báo tiếng Việt. Service chuyển lỗi dữ liệu đã biết thành lỗi nghiệp vụ; lỗi không dự kiến được log ở server và hiển thị trang 500 chung.

## 5. Thiết kế exception chung

| Tình huống | Nơi xử lý | Hành vi cần giữ |
|---|---|---|
| Bean Validation hoặc xung đột có thể sửa trên form | Controller với `BindingResult`; bắt exception nghiệp vụ có `field`/mã lỗi | Render lại chính form, giữ dữ liệu đã nhập và lỗi cạnh field; không chuyển mọi lỗi sang trang 409 |
| Xung đột của thao tác không có form (ngừng/kích hoạt/hủy) | Controller với `RedirectAttributes`, hoặc handler chuyên biệt theo route nếu cần | Redirect về trang trước và flash `errorMessage` như hiện nay |
| ID không tồn tại | `ResourceNotFoundException` và `@ControllerAdvice` cho MVC | HTTP 404 và template `error/404` |
| Lỗi DB không dự kiến | Handler cho `DataAccessException` chưa được chuyển thành lỗi nghiệp vụ | Log nguyên nhân ở server; HTTP 500 và template `error/500`, không lộ SQL/credential |
| Thiếu quyền/chưa đăng nhập | Spring Security | Giữ nguyên 403 hoặc chuyển đến login; advice không bắt `AccessDeniedException`/`AuthenticationException` |

Tạo một kiểu lỗi nghiệp vụ có `code` ổn định và `field` tùy chọn; chỉ thêm subtype khi cách xử lý khác nhau. Chuyển dần các exception lồng trong service sang `exception` theo từng module, sau khi test controller cũ đã có. Không dùng một `@ExceptionHandler(Exception.class)` bao trùm toàn ứng dụng ở giai đoạn đầu. Advice MVC không được biến phản hồi JSON của endpoint chẩn đoán thành HTML.

Các file dự kiến: `exception/BusinessConflictException.java`, `exception/ResourceNotFoundException.java` và `exception/MvcExceptionHandler.java`. Đối với lỗi unique/constraint Oracle đã biết (ví dụ số bàn trùng, hóa đơn trùng phiên, mã giao dịch trùng), service ánh xạ sang mã lỗi nghiệp vụ tương ứng; không dựa vào toàn bộ chuỗi thông báo lỗi Oracle để quyết định UI.

## 6. Thứ tự thực hiện và cổng kiểm tra

| Giai đoạn | Công việc | Điều kiện hoàn tất trước khi tiếp tục |
|---|---|---|
| 0. Chốt baseline | Ghi lại các route, role, view/redirect, lỗi form, dữ liệu mẫu và SQL trọng yếu. Chạy test mặc định và Oracle opt-in hiện có; giữ ảnh Chrome của luồng M12 làm mốc | Baseline xanh hoặc ghi rõ lỗi có trước refactor; không sửa lỗi không liên quan trong cùng commit |
| 1. Thử trên module nhỏ | Tạo `CategoryRepository`, chuyển SQL từ `CategoryService`; sau đó `TableRepository`/`TableStatusRepository` và `TableService`. Giữ API public của service, transaction và constraint bàn | CRUD, bàn tròn/chữ nhật, khu vực, trạng thái, role và CSRF đạt; trang form/404 giữ nguyên |
| 2. CRUD và đọc dữ liệu | Chuyển `MenuItemService`, `CustomerService`, `EmployeeService`; tiếp đến `ModuleReadService`, `DashboardService`, `ReportService` sang repository đọc tương ứng | Tìm/lọc/sắp xếp/phân trang, soft delete, giá món, số liệu dashboard/báo cáo khớp SQL trước refactor |
| 3. Đặt bàn và phiên | Tạo `ReservationRepository`, `SessionRepository`; chuyển từng use case, không thay đổi thứ tự khóa và kiểm tra bàn. Cố định lỗi xung đột lịch/đủ sức chứa | Test đặt bàn, nhận khách, mở/đóng phiên và test hai luồng chiếm bàn đồng thời đạt |
| 4. POS và thanh toán | Tạo `OrderRepository`, `BillRepository` và `PaymentRepository`; giữ snapshot giá, trạng thái món, idempotency thanh toán, đối chiếu tổng tiền | Oracle integration và luồng đặt bàn → phục vụ → hóa đơn → thanh toán đạt; không có ghi một phần khi lỗi |
| 5. Tài khoản và bảo mật | Chuyển `AccountService`, `AccountStateService`, `AccountPasswordResetService`, `OracleUserDetailsService`; cuối cùng chuyển SQL của `DatabaseTestController` sang repository chẩn đoán | BCrypt, lời mời một lần, reset mật khẩu, khóa tài khoản/phiên và role/CSRF đạt; `/api/test-db` vẫn chỉ ở profile `demo` |
| 6. Exception chung và dọn mã | Chuẩn hóa exception còn lồng trong service, thêm MVC advice cho 404 và lỗi DB chưa xử lý; xóa import/JDBC dư | Tất cả gate dưới đây đạt; không còn `JdbcTemplate` ở service/controller (trừ ngoại lệ được ghi rõ); không đổi schema |

Mỗi giai đoạn là một commit riêng. Nếu cổng kiểm tra thất bại, sửa trong chính giai đoạn đó hoặc hoàn nguyên commit; không chuyển tiếp với lỗi chưa giải thích.

## 7. Bộ kiểm tra bắt buộc

Chạy từ thư mục dự án trên Windows; các test Oracle cần `DB_PASSWORD` trong process. Không tạo dữ liệu demo cố định hoặc sửa schema để chạy test.

```powershell
$env:DB_PASSWORD = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User')
.\mvnw.cmd test
.\mvnw.cmd '-Dtest=OracleIntegrationTests,SessionConcurrencyOracleTests,OrderOracleIntegrationTests,BillOracleIntegrationTests,P1OracleIntegrationTests,P1OraclePageTests,TableMapOracleTests' '-Dambergris.oracle.it=true' test
.\mvnw.cmd '-Dtest=M12WebFlowOracleTests,M12OracleEvidenceTests' '-Dambergris.oracle.it=true' test
.\mvnw.cmd '-Dtest=TableMapBrowserOracleTests,M12BrowserOracleTests' '-Dambergris.browser.it=true' test
```

- Sau giai đoạn 1–2, chạy test mặc định và Oracle test liên quan; sau giai đoạn 3–5, chạy thêm test đồng thời/luồng tiền. Chrome dùng cho các trang hoặc luồng đã đổi, ở 1280/768/390 px. Nếu browser test timeout do điều kiện chờ, xác định nguyên nhân và làm test ổn định trước khi chấp nhận gate.
- Bổ sung test tại **ranh giới repository/service** cho SQL nhiều bảng, lock, phân trang, số tiền và ánh xạ lỗi; tránh test chỉ xác nhận lại câu lệnh hoặc mock toàn bộ logic. Kiểm tra kết quả DB và HTML/HTTP quan sát được.
- Đối chiếu trước/sau bằng các kịch bản: tạo/sửa/ngừng bàn; lịch đặt trùng; hai yêu cầu nhận cùng bàn; gọi món kg/suất; hủy/chuyển trạng thái món; thanh toán nhiều lần; khóa tài khoản và thử phiên cũ; 403/404/500; CSRF POST.

## 8. Tiêu chí nghiệm thu cuối

- Tất cả test bắt buộc xanh, luồng Chrome chính chạy được với Oracle thật; số liệu báo cáo/hoá đơn không đổi. Nếu một test không thể chạy, ghi rõ lý do và phần chưa xác minh.
- Controller không chứa SQL; Service không chứa `JdbcTemplate` hoặc câu SQL; Repository không chứa logic HTTP/UI. Các trường hợp ngoại lệ phải được nêu rõ trong tài liệu.
- Không mất thông báo lỗi tại form, không đổi quyền truy cập, không tạo endpoint mới, không đổi schema Oracle và không ghi secret vào repository.
- Mỗi module có commit riêng và có thể hoàn nguyên độc lập nếu xuất hiện hồi quy.

## 9. Tiến độ thực hiện

- Giai đoạn 0: hoàn tất; baseline và bằng chứng ở `REFACTOR_PHASE_0_BASELINE.md`.
- Giai đoạn 1: hoàn tất; mã, cổng kiểm tra và giới hạn ở `REFACTOR_PHASE_1_RESULT.md`.
- Giai đoạn 2: hoàn tất; mã, cổng kiểm tra và giới hạn ở `REFACTOR_PHASE_2_RESULT.md`.
- Giai đoạn 3: hoàn tất; mã, cổng kiểm tra và giới hạn ở `REFACTOR_PHASE_3_RESULT.md`.
- Giai đoạn 4: hoàn tất; mã, cổng kiểm tra và giới hạn ở `REFACTOR_PHASE_4_RESULT.md`.
- Giai đoạn 5: hoàn tất; mã, cổng kiểm tra và giới hạn ở `REFACTOR_PHASE_5_RESULT.md`.
- Giai đoạn 6: hoàn tất; mã, cách xử lý exception và kết quả kiểm tra ở `REFACTOR_PHASE_6_RESULT.md`.
