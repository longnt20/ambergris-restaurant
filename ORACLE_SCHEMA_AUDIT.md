# Đối chiếu DDL Oracle cho luồng demo

**Kiểm tra trực tiếp:** 06/12/2026, schema `NHHS_USER`, service `FREEPDB1`. Bài audit chỉ đọc là `OracleDemoAuditTest`; báo cáo đầy đủ cho từng cột và constraint được tạo tại `target/oracle-demo-audit.md` (thư mục bị Git bỏ qua). Không có thay đổi schema hoặc dữ liệu trong bước audit.

**Bổ sung sau audit:** Ngày 06/12/2026 đã áp dụng `database/2026-12-06-table-shape.sql` vào schema `NHHS_USER`. `RESTAURANT_TABLES.TABLE_SHAPE` là `VARCHAR2(20) NOT NULL DEFAULT 'ROUND'`; `CK_RESTAURANT_TABLE_SHAPE` chỉ chấp nhận `ROUND` và `RECTANGULAR`. Mười bàn hiện có nhận giá trị `ROUND`, không đổi sức chứa, khu vực hoặc trạng thái. Dùng `scripts/apply-table-shape.ps1` để áp dụng idempotent cho một schema khác.

| Bảng | Khóa / identity | Cột bắt buộc không có default | Cột tùy chọn | CHECK và UNIQUE chính | FK |
|---|---|---|---|---|---|
| `SERVICE_SESSIONS` | `SESSION_ID` identity, PK | `EMPLOYEE_ID`, `NUMBER_OF_PEOPLE` | `RESERVATION_ID`, `END_TIME` | Người > 0; trạng thái `ACTIVE/CLOSED/CANCELLED`; kết thúc ≥ bắt đầu; `RESERVATION_ID` unique | `EMPLOYEES`, `RESERVATIONS` |
| `SESSION_TABLES` | PK (`SESSION_ID`, `TABLE_ID`) | Cả hai cột | — | Không có unique riêng cho `TABLE_ID` | `SERVICE_SESSIONS`, `RESTAURANT_TABLES` |
| `MENU_CATEGORIES` | `CATEGORY_ID` identity, PK | `CATEGORY_NAME` | `DESCRIPTION` | Tên danh mục unique; `IS_ACTIVE` chỉ nhận 0/1 | — |
| `MENU_ITEMS` | `ITEM_ID` identity, PK | `CATEGORY_ID`, `ITEM_NAME`, `CURRENT_PRICE`, `SELLING_UNIT` | `DESCRIPTION` | Giá không âm (`NUMBER(14,2)`); đơn vị `KG/PORTION/PIECE/PLATE/BOTTLE/CAN`; `IS_ACTIVE` và `IS_AVAILABLE` chỉ nhận 0/1 | `MENU_CATEGORIES` |
| `ORDERS` | `ORDER_ID` identity, PK | `SESSION_ID`, `EMPLOYEE_ID` | `NOTE` | Trạng thái `PENDING/CONFIRMED/PREPARING/SERVED/CANCELLED` | `SERVICE_SESSIONS`, `EMPLOYEES` |
| `ORDER_ITEMS` | `ORDER_ITEM_ID` identity, PK | `ORDER_ID`, `ITEM_ID`, `ITEM_NAME_SNAPSHOT`, `QUANTITY`, `UNIT_PRICE`, `UNIT_NAME` | `NOTE` | Số lượng > 0 (`NUMBER(10,3)`); giá ≥ 0 (`NUMBER(14,2)`); trạng thái `WAITING/PREPARING/READY/SERVED/CANCELLED` | `ORDERS`, `MENU_ITEMS` |
| `BILLS` | `BILL_ID` identity, PK | `SESSION_ID`, `EMPLOYEE_ID` | `ISSUED_AT` | Số tiền không âm; `FINAL_AMOUNT = SUBTOTAL_AMOUNT - DISCOUNT_AMOUNT + TAX_AMOUNT + SERVICE_CHARGE_AMOUNT`; `SESSION_ID` unique; trạng thái `DRAFT/ISSUED/VOID`; thanh toán `UNPAID/PARTIALLY_PAID/PAID/REFUNDED` | `SERVICE_SESSIONS`, `EMPLOYEES` |
| `PAYMENTS` | `PAYMENT_ID` identity, PK | `BILL_ID`, `AMOUNT`, `PAYMENT_METHOD` | `TRANSACTION_REFERENCE`, `PAID_AT` | Số tiền > 0; phương thức `CASH/CARD/BANK_TRANSFER/E_WALLET/OTHER`; trạng thái `PENDING/SUCCESS/FAILED/VOIDED/REFUNDED`; mã giao dịch unique | `BILLS` |

`START_TIME`, `ORDER_TIME`, `CREATED_AT` và một số cột trạng thái/số tiền có default Oracle, xem báo cáo đầy đủ. `ISSUED_AT` và `PAID_AT` cho phép NULL, vì vậy service phải đặt thời điểm khi phát hành/thu tiền thành công. Bảng `SESSION_TABLES` không có constraint ngăn cùng bàn thuộc hai phiên ACTIVE; thao tác mở phiên phải khóa và kiểm tra bàn trong transaction. `UQ_SESSION_RESERVATION` ngăn nhận cùng đặt bàn hai lần; `UQ_BILL_SESSION` ngăn lập hai hóa đơn cho một phiên. `UQ_PAYMENT_TRANSACTION` hỗ trợ chặn mã giao dịch trùng, nhưng service vẫn phải kiểm tra số tiền còn thiếu và xử lý đồng thời.

Các giá trị đang có trong dữ liệu mẫu: phiên `ACTIVE/CLOSED`; order `PREPARING/SERVED`; món `WAITING/PREPARING/SERVED`; hóa đơn `ISSUED`; payment `SUCCESS`; phương thức `BANK_TRANSFER/CARD/CASH/E_WALLET`. Đây là giá trị quan sát, không thay thế tập giá trị CHECK ở trên.

## Tài khoản demo

| Vai trò | Tài khoản | Nhân viên liên kết đang hoạt động | Hash đúng dạng BCrypt |
|---|---|---:|---:|
| ADMIN | `admin01` | Có | Có |
| MANAGER | `manager01` | Có | Chưa |
| WAITER | `waiter01` / `waiter02` | Có | Có / Chưa |
| CASHIER | `cashier01` | Có | Có |

Audit đọc lại ngày 06/12/2026 cho thấy `admin01`, `waiter01`, `cashier01` có hash đúng dạng BCrypt; `manager01` và `waiter02` chưa có. Kết quả này chưa xác nhận đăng nhập bằng mật khẩu demo. Chủ dự án có thể chạy `reset-account-password.ps1` tương tác cho tài khoản còn thiếu; `waiter02` chỉ cần đặt lại nếu dùng trong demo. Script nhập mật khẩu ẩn và không ghi vào Git/chat. Chỉ xem tài khoản sẵn sàng khi có hash BCrypt và đăng nhập thực tế thành công.

Chạy script một lần cho mỗi tài khoản từ thư mục dự án:

```powershell
.\reset-account-password.ps1
```

Sau đó kiểm tra lại mà không hiện mật khẩu:

```powershell
$env:DB_PASSWORD = [Environment]::GetEnvironmentVariable('DB_PASSWORD', 'User')
.\mvnw.cmd '-Dtest=OracleDemoAuditTest' '-Dambergris.oracle.audit=true' test
```
