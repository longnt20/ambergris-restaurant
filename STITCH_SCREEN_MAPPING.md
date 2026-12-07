# Stitch screen mapping

Project: **Ambergris Restaurant Management System** (`9696739724736622267`). Every screen has HTML at `projects/9696739724736622267/files/{Screen ID}` through Stitch MCP. Stitch returns an empty `screenshot` object for each screen; the project thumbnail is available separately. Desktop designs are 1280px wide; mobile designs are 390px wide.

| Screen | Screen ID | Module | Current route/view | Implementation state |
|---|---|---|---|---|
| Tổng quan phục vụ | Không có màn hình Stitch riêng | M11 | `/dashboard`, `dashboard/waiter` | Dùng design system dashboard Ambergris; phiên của nhân viên, món sẵn sàng và đặt bàn còn lại trong ngày. |
| Tổng quan thu ngân | Không có màn hình Stitch riêng | M11 | `/dashboard`, `dashboard/cashier` | Dùng design system dashboard Ambergris; tiền đã thu trong ngày, hóa đơn chưa thanh toán và phiên chờ lập hóa đơn. |
| Đăng nhập | `node_10567561340940112745` | M03 | `/login`, `auth/login` | Working, visual alignment needed |
| Đăng ký tài khoản | `node_2162723033723997034` | M03 | `GET/POST /register`, `auth/register` | Invitation token activation, password setup; Chrome preview at 1280/390 px |
| Tổng quan nhà hàng | `node_12346521482900019706` | M11 | `/dashboard`, `dashboard/index` | Oracle-backed |
| Trang chủ công khai | `node_6904788157340709754` | P2 | None | Deferred public site |
| Sơ đồ bàn ăn | `node_10667778521497210381` | M04 | `/tables`, `tables/index`; `/tables/new`, `tables/form` | Oracle-backed create/edit/disable; area filter; ROUND/RECTANGULAR illustrations with capacity-based seats |
| Quản lý đặt bàn | `node_1674670138279343277` | M07 | `/reservations`, `reservations/index` with `reservations/create-modal`; `reservations/form` for edit; `/sessions/new?reservationId={id}` | Date/status filters, create modal with old-customer search/new-customer tab, edit/confirm/cancel and check-in implemented |
| Phiên phục vụ | `node_15091178873248009190` | M08 | `/sessions`, `sessions/index`; `/sessions/new`, `sessions/form`; `/sessions/{id}`, `sessions/detail` | Walk-in/check-in, live cards, detail and paid-bill close implemented; Chrome preview at 1280/768/390 reviewed, live-user QA pending |
| Gọi món POS | `node_6727670785031772892` | M09 | `/sessions/{id}/orders`, `orders/pos`; `/orders` list | Session POS and order writes implemented; Chrome preview at 1280 px reviewed, live-user QA pending |
| Màn hình bếp | Không có trong 22 màn hình Stitch | M09 | `/kitchen`, `kitchen/index` | Bảng bếp ba trạng thái dùng design system và màu POS Stitch; hiển thị bàn, món, giờ gọi, phút chờ; tự cập nhật mỗi 15 giây. Chrome đã kiểm tra tại 1280/768/390 px và qua luồng Oracle. |
| Hóa đơn và thanh toán | `node_14056122119732982485` | M10 | `/bills`, `bills/index`; `/sessions/{id}/bill/new`, `bills/new`; `/bills/{id}`, `bills/detail`; `/bills/{id}/print`, `bills/print` | Oracle-backed issue/payment/print implemented; Chrome preview at 1280 px reviewed, live-user QA pending |
| Danh mục món ăn | `node_598049850732370965` | M01 | `/categories`, `module/list` and `categories/form` | Working CRUD |
| Thực đơn | `node_3278575520841748580` | M02 | `/menu-items`, `menu/index` and `menu/form` | Category JOIN, category/status filters and soft deactivation |
| Khách hàng | `node_3866469909240510011` | M05 | `/customers`, `module/list` and `customers/form` | Working CRUD |
| Nhân viên | `node_6655568672066997796` | M06 | `/employees`, `employees/index` and `employees/form` | Create/edit/deactivate/reactivate; Chrome preview at 1280/390 px |
| Tài khoản và phân quyền | `node_2425900729818186081` | M03/M06 | `/users`, `users/index` | Admin invitation, role/lock/reset; Chrome preview at 1280/390 px |
| Thống kê doanh thu & Báo cáo | `node_7916959252881378588` | M11 | `/reports`, `reports/index` | Oracle payment totals, daily/method/area charts; Chrome preview at 1280/390 px |
| 403 | `node_17660650039064170423` | M00/M03 | `error/403` | Existing |
| 404 | `node_4902366562762728670` | M00 | `error/404` | Existing |
| 500 | `node_12596020417047108492` | M00 | `error/500` | Existing |
| Trang chủ mobile | `node_6203576949494714592` | P2 | None | Responsive public variant, deferred |
| Sơ đồ bàn ăn mobile | `node_2878489613187758013` | M04 | `/tables`, `tables/index` | Responsive cards with horizontally scrollable area chips and accurate seat count |
| Gọi món POS mobile | `node_5564532301752116529` | M09 | `/sessions/{id}/orders`, `orders/pos` | Responsive variant reviewed at 390 px in Chrome preview, live-user QA pending |
| Hóa đơn và thanh toán mobile | `node_6246903110086790203` | M10 | `/bills/{id}`, `bills/detail` | Responsive variant reviewed at 390 px in Chrome preview, live-user QA pending |

Stitch also contains an `Ambergris — Design System` canvas asset, not counted among the 22 screens. Its manifest names Badge, Button, Card, Input Field and Table. Other reusable UI patterns in the HTML include shell, page header, filters, pagination, confirmation, empty/error states, KPI and chart cards. No Profile or Settings screen appears in the Stitch project.

M12 update (06/12/2026): `list_screens` still returns HTML for all 22 screens and no individual screenshot resource. The authenticated Chrome flow saved 66 captures at 1280/768/390 px under `target/visual-qa/m12-browser/`; see `M12_NGHIEM_THU_BAN_GIAO.md` for the verification scope and remaining manual checks.
