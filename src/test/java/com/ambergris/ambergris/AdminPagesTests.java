package com.ambergris.ambergris;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.doThrow;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;

import java.util.List;
import java.util.Map;

import com.ambergris.ambergris.service.ModuleReadService;
import com.ambergris.ambergris.service.CategoryService;
import com.ambergris.ambergris.service.MenuItemService;
import com.ambergris.ambergris.service.MenuImageStorage;
import com.ambergris.ambergris.service.ReservationService;
import com.ambergris.ambergris.service.SessionService;
import com.ambergris.ambergris.service.OrderService;
import com.ambergris.ambergris.service.BillService;
import com.ambergris.ambergris.dto.SessionForm;
import com.ambergris.ambergris.service.TableStatusService;
import com.ambergris.ambergris.service.TableService;
import com.ambergris.ambergris.service.ReportService;
import com.ambergris.ambergris.service.DashboardService;
import com.ambergris.ambergris.service.RoleDashboardService;
import com.ambergris.ambergris.service.AccountPrincipal;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import com.ambergris.ambergris.service.AccountStateService;
import com.ambergris.ambergris.service.AccountService;
import com.ambergris.ambergris.service.EmployeeService;
import com.ambergris.ambergris.exception.ResourceNotFoundException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AdminPagesTests {
    @Autowired MockMvc mvc;
    @Autowired MenuImageStorage menuImages;
    @MockitoBean ModuleReadService modules;
    @MockitoBean CategoryService categories;
    @MockitoBean MenuItemService items;
    @MockitoBean ReservationService reservations;
    @MockitoBean SessionService sessions;
    @MockitoBean OrderService orders;
    @MockitoBean BillService bills;
    @MockitoBean TableStatusService tableStatus;
    @MockitoBean TableService tables;
    @MockitoBean ReportService reports;
    @MockitoBean DashboardService dashboardService;
    @MockitoBean RoleDashboardService roleDashboardService;
    @MockitoBean AccountStateService accountState;
    @MockitoBean AccountService accountService;
    @MockitoBean EmployeeService employees;

    @BeforeEach
    void activeMockAccounts() { when(accountState.matches(any())).thenReturn(true); }

    @Test
    void mvcNotFoundAndDatabaseFailureUseSafeErrorPages() throws Exception {
        when(categories.find(999L)).thenThrow(new ResourceNotFoundException("Không tìm thấy danh mục."));
        mvc.perform(get("/categories/999/edit").with(user("admin").roles("ADMIN")))
                .andExpect(status().isNotFound())
                .andExpect(view().name("error/404"))
                .andExpect(content().string(containsString("404")));

        when(categories.find(998L)).thenThrow(new DataAccessResourceFailureException("SQL secret detail"));
        mvc.perform(get("/categories/998/edit").with(user("admin").roles("ADMIN")))
                .andExpect(status().isInternalServerError())
                .andExpect(view().name("error/500"))
                .andExpect(content().string(containsString("500")))
                .andExpect(content().string(not(containsString("SQL secret detail"))));
    }

    @Test
    void publicLoginRendersAndAdminRequiresAuthentication() throws Exception {
        mvc.perform(get("/login")).andExpect(status().isOk()).andExpect(content().string(containsString("Đăng nhập")));
        mvc.perform(get("/register")).andExpect(status().isOk()).andExpect(content().string(containsString("Mã nhân viên hoặc mã mời")));
        mvc.perform(get("/dashboard")).andExpect(status().is3xxRedirection());
    }

    @Test
    void waiterCanSeeTableCardsButNotAccountManagement() throws Exception {
        var table = new ModuleReadService.Module("tables", "Sơ đồ bàn ăn", "RESTAURANT_TABLES", "Bàn", "bi-grid");
        var snapshot = new ModuleReadService.Snapshot(
                List.of("TABLE_NUMBER", "CAPACITY", "AREA", "STATUS"),
                List.of(Map.of("TABLE_NUMBER", "Bàn 01", "CAPACITY", "4", "AREA", "Tầng 1", "STATUS", "ACTIVE")),
                1L, null, 1, 1, "");
        when(modules.module("tables")).thenReturn(table);
        when(modules.snapshot(eq(table), eq(""), eq(1))).thenReturn(snapshot);
        when(tableStatus.current()).thenReturn(Map.of());
        mvc.perform(get("/tables").with(user("waiter").roles("WAITER"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Bàn 01")))
                .andExpect(content().string(not(containsString("Tài khoản và phân quyền"))));
        mvc.perform(get("/users").with(user("waiter").roles("WAITER"))).andExpect(status().isForbidden());
    }

    @Test
    void managerDashboardRendersLiveCountCards() throws Exception {
        when(dashboardService.load(any(LocalDate.class))).thenReturn(
                new DashboardService.Dashboard(BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, 0, 0, 0, 0,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null));
        mvc.perform(get("/dashboard").with(user("manager").roles("MANAGER"))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Tổng quan nhà hàng")))
                .andExpect(content().string(containsString("Tổng hóa đơn trong ngày")));
    }

    @Test
    void employeeNameAppearsInSharedHeaderAndDashboard() throws Exception {
        var account = new AccountPrincipal("manager01", "Nguyễn Hải Anh", "hash",
                List.of(new SimpleGrantedAuthority("ROLE_MANAGER")));
        when(dashboardService.load(any(LocalDate.class))).thenReturn(
                new DashboardService.Dashboard(BigDecimal.ZERO, BigDecimal.ZERO, 0, 0, 0, 0, 0, 0,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null));
        mvc.perform(get("/dashboard").with(user(account))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Xin chào, Nguyễn Hải Anh")))
                .andExpect(content().string(containsString("Tài khoản Nguyễn Hải Anh")));
        mvc.perform(get("/reports").with(user(account))).andExpect(status().isOk())
                .andExpect(content().string(containsString("Tài khoản Nguyễn Hải Anh")))
                .andExpect(content().string(not(containsString("Tài khoản manager01"))));
    }

    @Test
    void cashierCannotViewManagementRevenue() throws Exception {
        when(roleDashboardService.cashier()).thenReturn(new RoleDashboardService.Cashier(
                BigDecimal.ZERO, 0, 0, BigDecimal.ZERO, 0, List.of(), List.of(), List.of(), List.of(), null));
        when(dashboardService.load(any(LocalDate.class))).thenReturn(
                new DashboardService.Dashboard(BigDecimal.valueOf(1250000), BigDecimal.valueOf(5000000), 0, 0, 0, 0, 0, 0,
                        List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), List.of(), null));
        mvc.perform(get("/dashboard").with(user("cashier").roles("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("Doanh thu trong ngày"))));
        mvc.perform(get("/reports").with(user("cashier").roles("CASHIER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void roleDashboardsRenderOperationalWorkWithoutLoadingManagerData() throws Exception {
        when(roleDashboardService.cashier()).thenReturn(new RoleDashboardService.Cashier(
                BigDecimal.valueOf(1250000), 2, 1, BigDecimal.valueOf(350000), 0,
                List.of(Map.of("BILL_ID", 71, "TABLE_NAMES", "Bàn 2", "AMOUNT_DUE", BigDecimal.valueOf(350000))),
                List.of(), List.of(), List.of(), null));
        mvc.perform(get("/dashboard").with(user("cashier").roles("CASHIER")))
                .andExpect(status().isOk()).andExpect(view().name("dashboard/cashier"))
                .andExpect(content().string(containsString("Thanh toán hôm nay")))
                .andExpect(content().string(containsString("Bàn 2")))
                .andExpect(content().string(not(containsString("Doanh thu theo tháng"))));

        when(roleDashboardService.waiter(any())).thenReturn(new RoleDashboardService.Waiter(
                1, 1, 0, List.of(Map.of("SESSION_ID", 19, "TABLE_NAMES", "Bàn 3",
                        "NUMBER_OF_PEOPLE", 2, "START_TIME", "18:30")),
                List.of(Map.of("SESSION_ID", 19, "ITEM_NAME", "Cá nướng", "QUANTITY", 1,
                        "UNIT_NAME", "phần", "ORDER_TIME", "18:32", "TABLE_NAMES", "Bàn 3")),
                List.of(), null));
        mvc.perform(get("/dashboard").with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk()).andExpect(view().name("dashboard/waiter"))
                .andExpect(content().string(containsString("Cá nướng")))
                .andExpect(content().string(not(containsString("Doanh thu theo tháng"))));

        mvc.perform(get("/dashboard").with(user("cook").roles("KITCHEN")))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/kitchen"));
        verify(dashboardService, never()).load(any(LocalDate.class));
    }

    @Test
    void managerCanRenderPagedModuleList() throws Exception {
        var category = ModuleReadService.MODULES.stream().filter(item -> item.key().equals("categories")).findFirst().orElseThrow();
        var snapshot = new ModuleReadService.Snapshot(List.of("CATEGORY_NAME"),
                List.of(Map.of("CATEGORY_NAME", "Hải sản tươi")), 26L, null, 2, 2, "Hải");
        when(modules.module("categories")).thenReturn(category);
        when(modules.snapshot(eq(category), eq("Hải"), eq(2))).thenReturn(snapshot);
        mvc.perform(get("/categories").param("q", "Hải").param("page", "2")
                .with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Hải sản tươi")))
                .andExpect(content().string(containsString("Trang 2/2")));
    }

    @Test
    void managerCanOpenCategoryForm() throws Exception {
        mvc.perform(get("/categories/new").with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tên danh mục")));
    }

    @Test
    void employeeAndAccountPagesRenderWithServerRoles() throws Exception {
        when(employees.list(eq(""), eq(""), eq(""), eq(1))).thenReturn(new EmployeeService.EmployeePage(
                List.of(new EmployeeService.EmployeeRow(21L, "Lê Văn Hùng", "0901000000", "WAITER",
                        LocalDate.of(2026, 1, 2), BigDecimal.valueOf(11000000), null, null, true)), 1, 1, 1));
        mvc.perform(get("/employees").with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Lê Văn Hùng")));
        mvc.perform(get("/employees/new").with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Mức lương")));
        mvc.perform(post("/employees").with(user("manager").roles("MANAGER"))
                .param("fullName", "Nhân viên").param("hireDate", "2026-01-02")
                .param("salary", "10000000").param("position", "WAITER"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/users").with(user("manager").roles("MANAGER"))).andExpect(status().isForbidden());
        when(accountService.list(eq(""), eq(""), eq(""), eq(1))).thenReturn(new AccountService.AccountPage(List.of(), 0, 1, 1));
        when(accountService.unassignedEmployees()).thenReturn(List.of());
        mvc.perform(get("/users").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Cấp tài khoản và phân quyền")));
    }

    @Test
    void inviteAndActivationRequireAdminOrValidCsrf() throws Exception {
        mvc.perform(post("/users/invitations").with(user("manager").roles("MANAGER")).with(csrf())
                .param("employeeId", "21").param("username", "employee21").param("role", "WAITER"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/users/invitations").with(user("admin").roles("ADMIN"))
                .param("employeeId", "21").param("username", "employee21").param("role", "WAITER"))
                .andExpect(status().isForbidden());
        when(accountService.invite(any())).thenReturn(new AccountService.Invitation("signed-token", "employee21"));
        mvc.perform(post("/users/invitations").with(user("admin").roles("ADMIN")).with(csrf())
                .param("employeeId", "21").param("username", "employee21").param("role", "WAITER"))
                .andExpect(status().is3xxRedirection());
        when(accountService.preview("signed-token")).thenReturn(new AccountService.InvitePreview(9L, 21L,
                "employee21", "Lê Văn Hùng", "employee@example.invalid", "0901000000", "WAITER"));
        mvc.perform(get("/register").param("invite", "signed-token"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Lê Văn Hùng")));
        mvc.perform(post("/register").param("invite", "signed-token").param("password", "StrongPassword123!")
                .param("confirmPassword", "StrongPassword123!"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/register").with(csrf()).param("invite", "signed-token")
                .param("password", "StrongPassword123!").param("confirmPassword", "StrongPassword123!"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void categoryFormRejectsMissingName() throws Exception {
        mvc.perform(post("/categories").with(user("manager").roles("MANAGER")).with(csrf())
                        .param("categoryName", "").param("description", "Mô tả"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Vui lòng nhập tên danh mục")));
    }

    @Test
    void categoryFormShowsDuplicateNameError() throws Exception {
        doThrow(new org.springframework.dao.DataIntegrityViolationException("UQ_MENU_CATEGORIES_NAME"))
                .when(categories).create(any());
        mvc.perform(post("/categories").with(user("manager").roles("MANAGER")).with(csrf())
                        .param("categoryName", "Hải sản").param("description", "Mô tả"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Tên danh mục đã tồn tại")));
    }

    @Test
    void managerCanOpenMenuItemForm() throws Exception {
        when(items.categories()).thenReturn(List.of());
        mvc.perform(get("/menu-items/new").with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Giá bán")))
                .andExpect(content().string(containsString("enctype=\"multipart/form-data\"")))
                .andExpect(content().string(containsString("type=\"file\"")));
    }

    @Test
    void managerCanSubmitAnImageFileWithCsrf() throws Exception {
        MockMultipartFile image = new MockMultipartFile("imageFile", "dish.png", "image/png",
                new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10});
        mvc.perform(multipart("/menu-items").file(image).with(user("manager").roles("MANAGER")).with(csrf())
                        .param("categoryId", "4").param("itemName", "Tôm sú")
                        .param("currentPrice", "120000").param("sellingUnit", "PLATE"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/menu-items"));
        verify(items).create(argThat(form -> form.getImageFile() != null
                && form.getImageFile().getOriginalFilename().equals("dish.png")));
    }

    @Test
    void invalidImageReturnsToTheMenuForm() throws Exception {
        doThrow(new MenuImageStorage.ImageUploadException("Chỉ chấp nhận ảnh JPG, PNG hoặc WebP hợp lệ."))
                .when(items).create(any());
        mvc.perform(multipart("/menu-items").file(new MockMultipartFile("imageFile", "fake.png", "image/png", new byte[]{1, 2, 3}))
                        .with(user("manager").roles("MANAGER")).with(csrf())
                        .param("categoryId", "4").param("itemName", "Tôm sú")
                        .param("currentPrice", "120000").param("sellingUnit", "PLATE"))
                .andExpect(status().isOk())
                .andExpect(view().name("menu/form"))
                .andExpect(content().string(containsString("Chỉ chấp nhận ảnh JPG, PNG hoặc WebP hợp lệ.")));
    }

    @Test
    void uploadedImagesRequireLogin() throws Exception {
        byte[] png = new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10};
        String path = menuImages.save(new MockMultipartFile("imageFile", "dish.png", "image/png", png));
        try {
            mvc.perform(get(path)).andExpect(status().is3xxRedirection());
            mvc.perform(get(path).with(user("manager").roles("MANAGER")))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("image/png"))
                    .andExpect(content().bytes(png));
        } finally {
            menuImages.deleteOwned(path);
        }
    }

    @Test
    void menuListUsesCategoryAndStatusFilters() throws Exception {
        when(items.categories()).thenReturn(List.of(new MenuItemService.CategoryOption(4L, "Hải sản", true)));
        when(items.list(eq("tôm"), eq(4L), eq("ACTIVE"), eq(1))).thenReturn(new MenuItemService.MenuPage(
                List.of(new MenuItemService.MenuRow(9L, "Tôm sú", "Hải sản", "/menu-images/00000000-0000-0000-0000-000000000001.png", new BigDecimal("120000"), "PLATE", true, true)), 1, 1, 1));
        mvc.perform(get("/menu-items").param("q", "tôm").param("categoryId", "4").param("status", "ACTIVE")
                        .with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Tôm sú")))
                .andExpect(content().string(containsString("Hải sản")))
                .andExpect(content().string(containsString("/menu-images/00000000-0000-0000-0000-000000000001.png")));
    }

    @Test
    void tableWritesRequireManagerAndCsrf() throws Exception {
        mvc.perform(get("/tables/new").with(user("waiter").roles("WAITER"))).andExpect(status().isForbidden());
        mvc.perform(get("/tables/new").with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Số bàn")));
        mvc.perform(post("/tables").with(user("manager").roles("MANAGER"))
                .param("tableNumber", "101").param("capacity", "4").param("area", "Sảnh"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tables").with(user("waiter").roles("WAITER")).with(csrf())
                .param("tableNumber", "101").param("capacity", "4").param("area", "Sảnh"))
                .andExpect(status().isForbidden());
    }

    @Test
    void waiterCanConfirmCleanTableOnlyWithCsrf() throws Exception {
        mvc.perform(post("/tables/7/ready").with(user("waiter").roles("WAITER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tables/7/ready").with(user("cashier").roles("CASHIER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tables/7/ready").with(user("waiter").roles("WAITER")).with(csrf()))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void waiterCanOpenReservationForm() throws Exception {
        when(reservations.list(eq(null), eq(""), eq(1)))
                .thenReturn(new ReservationService.ReservationPage(List.of(), 1, 1, 0));
        when(reservations.customers()).thenReturn(List.of(Map.of("CUSTOMER_ID", 1L, "FULL_NAME", "Nguyễn An", "PHONE", "0901234567")));
        when(reservations.tables()).thenReturn(List.of(Map.of("TABLE_ID", 2L, "TABLE_NUMBER", "02", "CAPACITY", 4, "AREA", "Tầng 1")));
        mvc.perform(get("/reservations/new").param("tableId", "2").with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk())
                .andExpect(view().name("reservations/index"))
                .andExpect(content().string(containsString("reservation-create-dialog")))
                .andExpect(content().string(containsString("Khách hàng mới")))
                .andExpect(content().string(containsString("Nhập tên hoặc số điện thoại")))
                .andExpect(content().string(containsString("Nguyễn An")))
                .andExpect(content().string(containsString("data-customer-result")))
                .andExpect(content().string(not(containsString("<select id=\"customer\""))))
                .andExpect(content().string(containsString("Bàn 02")))
                .andExpect(content().string(containsString("checked=\"checked\"")));
    }

    @Test
    void reservationActionFeedbackUsesSharedToast() throws Exception {
        when(reservations.list(eq(null), eq(""), eq(1)))
                .thenReturn(new ReservationService.ReservationPage(List.of(), 1, 1, 0));
        mvc.perform(get("/reservations").with(user("cashier").roles("CASHIER"))
                .flashAttr("successMessage", "Đã hủy đặt bàn."))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-app-toast=\"success\"")))
                .andExpect(content().string(containsString("Đã hủy đặt bàn.")));
    }

    @Test
    void invalidReservationKeepsModalAndInput() throws Exception {
        when(reservations.list(eq(null), eq(""), eq(1)))
                .thenReturn(new ReservationService.ReservationPage(List.of(), 1, 1, 0));
        mvc.perform(post("/reservations").with(user("waiter").roles("WAITER")).with(csrf())
                        .param("customerMode", "NEW").param("newCustomerName", "Khách thử"))
                .andExpect(status().isOk())
                .andExpect(view().name("reservations/index"))
                .andExpect(content().string(containsString("data-open-on-load=\"true\"")))
                .andExpect(content().string(containsString("name=\"newCustomerName\" value=\"Kh&aacute;ch thử\"")));
    }

    @Test
    void newCustomerContactConflictAppearsInsideModal() throws Exception {
        when(reservations.list(eq(null), eq(""), eq(1)))
                .thenReturn(new ReservationService.ReservationPage(List.of(), 1, 1, 0));
        when(reservations.createConfirmed(any())).thenThrow(
                new ReservationService.ReservationConflictException("newCustomerPhone", "Số điện thoại đã được sử dụng."));
        mvc.perform(post("/reservations").with(user("waiter").roles("WAITER")).with(csrf())
                        .param("customerMode", "NEW").param("newCustomerName", "Khách thử")
                        .param("newCustomerPhone", "0901234567")
                        .param("arrivalTime", "2036-01-01T18:00")
                        .param("expectedEndTime", "2036-01-01T20:00")
                        .param("numberOfPeople", "2").param("tableIds", "2"))
                .andExpect(status().isOk())
                .andExpect(view().name("reservations/index"))
                .andExpect(content().string(containsString("Số điện thoại đã được sử dụng.")))
                .andExpect(content().string(containsString("data-open-on-load=\"true\"")));
    }

    @Test
    void staffReservationIsConfirmedWithoutASecondAction() throws Exception {
        when(reservations.createConfirmed(any())).thenReturn(42L);
        mvc.perform(post("/reservations").with(user("waiter").roles("WAITER")).with(csrf())
                        .param("customerId", "1")
                        .param("arrivalTime", "2036-01-01T18:00")
                        .param("expectedEndTime", "2036-01-01T20:00")
                        .param("numberOfPeople", "2").param("tableIds", "2"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/reservations"));
        verify(reservations).createConfirmed(any());
        verify(reservations, never()).create(any());
    }

    @Test
    void cashierDoesNotSeeReservationCreateModal() throws Exception {
        when(reservations.list(eq(null), eq(""), eq(1)))
                .thenReturn(new ReservationService.ReservationPage(List.of(), 1, 1, 0));
        mvc.perform(get("/reservations").with(user("cashier").roles("CASHIER")))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("id=\"reservation-create-dialog\""))))
                .andExpect(content().string(not(containsString("data-open-reservation"))));
    }

    @Test
    void waiterCanUseReservationActionsFromList() throws Exception {
        when(reservations.list(eq(null), eq(""), eq(1))).thenReturn(new ReservationService.ReservationPage(
                List.of(new ReservationService.ReservationRow(15L, "Nguyễn An", "0901234567",
                        java.time.LocalDateTime.of(2026, 12, 7, 18, 0), 2, "02", "PENDING")), 1, 1, 1));
        mvc.perform(get("/reservations").with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/reservations/15/confirm")))
                .andExpect(content().string(containsString("/reservations/15/cancel")));
    }

    @Test
    void confirmedReservationLinksToCheckIn() throws Exception {
        when(reservations.list(eq(null), eq(""), eq(1))).thenReturn(new ReservationService.ReservationPage(
                List.of(new ReservationService.ReservationRow(15L, "Nguyễn An", "0901234567",
                        java.time.LocalDateTime.of(2026, 12, 7, 18, 0), 2, "02", "CONFIRMED")), 1, 1, 1));
        mvc.perform(get("/reservations").with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("/sessions/new?reservationId=15")));
    }

    @Test
    void reservationListAcceptsDateAndStatusFilters() throws Exception {
        LocalDate date = LocalDate.of(2026, 12, 7);
        when(reservations.list(eq(date), eq("CONFIRMED"), eq(1)))
                .thenReturn(new ReservationService.ReservationPage(List.of(), 1, 1, 0));
        mvc.perform(get("/reservations").param("date", "2026-12-07").param("status", "CONFIRMED")
                        .with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Không có lịch đặt phù hợp")));
    }

    @Test
    void sessionPagesAndCloseRespectRoleAndCsrf() throws Exception {
        SessionForm form = new SessionForm();
        form.setEmployeeId(3L);
        form.setExpectedEndTime(java.time.LocalDateTime.now().plusHours(2));
        when(sessions.newForm(eq(null), any())).thenReturn(form);
        when(sessions.tables()).thenReturn(List.of(Map.of("TABLE_ID", 2L, "TABLE_NUMBER", "02", "CAPACITY", 4, "AREA", "Sảnh")));
        when(sessions.employees(any())).thenReturn(List.of(Map.of("EMPLOYEE_ID", 3L, "FULL_NAME", "Lan", "POSITION", "WAITER")));
        when(sessions.recent(eq(true))).thenReturn(List.of());
        mvc.perform(get("/sessions").with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Mở phiên khách vãng lai")));
        mvc.perform(get("/sessions/new").with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Bàn 02")));
        mvc.perform(get("/sessions/new").with(user("cashier").roles("CASHIER"))).andExpect(status().isForbidden());
        mvc.perform(post("/sessions/7/close").with(user("cashier").roles("CASHIER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/sessions/7/close").with(user("waiter").roles("WAITER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void sessionCardAndDetailRenderWithoutEnablingUnpaidClose() throws Exception {
        when(sessions.recent(eq(true))).thenReturn(List.of(Map.of(
                "SESSION_ID", 7L, "NUMBER_OF_PEOPLE", 2, "STATUS", "ACTIVE", "EMPLOYEE_NAME", "Lan",
                "TABLE_NAMES", "02", "ORDER_COUNT", 0, "PAYMENT_STATUS", "UNPAID")));
        mvc.perform(get("/sessions").with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Bàn 02")));
        when(sessions.detail(7L)).thenReturn(new SessionService.SessionDetail(
                Map.of("SESSION_ID", 7L, "NUMBER_OF_PEOPLE", 2, "STATUS", "ACTIVE", "EMPLOYEE_NAME", "Lan"),
                List.of(Map.of("TABLE_NUMBER", "02", "AREA", "Sảnh", "CAPACITY", 4)), List.of(), List.of()));
        mvc.perform(get("/sessions/7").with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Chỉ xác nhận khách rời bàn sau khi hóa đơn")))
                .andExpect(content().string(not(containsString("action=\"/sessions/7/close\""))));
    }

    @Test
    void confirmedCheckInFormAndPaidCloseControlRender() throws Exception {
        SessionForm form = new SessionForm();
        form.setReservationId(15L);
        form.setEmployeeId(3L);
        form.setExpectedEndTime(java.time.LocalDateTime.now().plusHours(2));
        form.setTableIds(List.of(2L));
        when(sessions.newForm(eq(15L), any())).thenReturn(form);
        when(sessions.tables()).thenReturn(List.of(Map.of("TABLE_ID", 2L, "TABLE_NUMBER", "02", "CAPACITY", 4, "AREA", "Sảnh")));
        when(sessions.employees(any())).thenReturn(List.of(Map.of("EMPLOYEE_ID", 3L, "FULL_NAME", "Lan", "POSITION", "WAITER")));
        mvc.perform(get("/sessions/new").param("reservationId", "15").with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Nhận khách và mở phiên")));
        when(sessions.detail(7L)).thenReturn(new SessionService.SessionDetail(
                Map.of("SESSION_ID", 7L, "NUMBER_OF_PEOPLE", 2, "STATUS", "ACTIVE", "EMPLOYEE_NAME", "Lan"),
                List.of(), List.of(), List.of(Map.of("BILL_ID", 9L, "STATUS", "ISSUED", "PAYMENT_STATUS", "PAID"))));
        mvc.perform(get("/sessions/7").with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("action=\"/sessions/7/close\"")));
    }

    @Test
    void waiterPosRendersRealMenuShapeAndSubmittedRounds() throws Exception {
        var line = new OrderService.OrderedLine(31L, "Tôm hùm", new BigDecimal("1.800"),
                new BigDecimal("2850000"), "KG", null, "WAITING", new BigDecimal("5130000.00"));
        var view = new OrderService.View(Map.of("SESSION_ID", 7L, "STATUS", "ACTIVE", "EMPLOYEE_ID", 3L,
                "NUMBER_OF_PEOPLE", 4, "EMPLOYEE_NAME", "Lan", "TABLE_NAMES", "02"),
                List.of(new OrderService.CategoryOption(2L, "Hải sản")),
                List.of(new OrderService.MenuOption(5L, 2L, "Tôm hùm", "Tươi sống", new BigDecimal("2850000"), "KG")),
                List.of(new OrderService.Round(10L, LocalDateTime.of(2026, 12, 6, 18, 0), "CONFIRMED", null,
                        List.of(line), new BigDecimal("5130000.00"), true)),
                new BigDecimal("5130000.00"), true, false, true);
        when(orders.view(eq(7L), eq(""), eq(null), any())).thenReturn(view);
        mvc.perform(get("/sessions/7/orders").with(user("waiter").roles("WAITER"))
                .flashAttr("successMessage", "Đã gửi bếp"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tôm hùm")))
                .andExpect(content().string(containsString("5.130.000")))
                .andExpect(content().string(containsString("Bàn 02")))
                .andExpect(content().string(containsString("phút chờ")))
                .andExpect(content().string(containsString("data-app-toast=\"success\"")))
                .andExpect(content().string(containsString("id=\"pos-success\"")))
                .andExpect(content().string(containsString("Gửi bếp")));
        mvc.perform(get("/sessions/7/orders/rounds").with(user("waiter").roles("WAITER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tôm hùm")))
                .andExpect(content().string(containsString("pos-rounds")));
    }

    @Test
    void orderWritesRequireRoleAndCsrf() throws Exception {
        mvc.perform(post("/sessions/7/orders").with(user("cashier").roles("CASHIER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/sessions/7/orders").with(user("waiter").roles("WAITER")))
                .andExpect(status().isForbidden());
        when(orders.submit(eq(7L), any(), any())).thenReturn(new OrderService.PlacedOrder(10L, BigDecimal.TEN));
        mvc.perform(post("/sessions/7/orders").with(user("waiter").roles("WAITER")).with(csrf())
                .param("items[0].itemId", "5").param("items[0].quantity", "1.8"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/sessions/7/orders/10/items/31/status").with(user("kitchen").roles("KITCHEN"))
                .with(csrf()).param("target", "PREPARING"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/sessions/7/orders/10/cancel").with(user("kitchen").roles("KITCHEN")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void kitchenBoardShowsTicketsAndProtectsTransitions() throws Exception {
        var ticket = new OrderService.KitchenTicket(7L, 10L, 31L, "02", "Tôm hùm",
                BigDecimal.ONE, "KG", "Ít cay", "Ra món nóng trước", "WAITING",
                LocalDateTime.now().minusMinutes(12));
        var preparing = new OrderService.KitchenTicket(7L, 10L, 32L, "02", "Hàu nướng",
                BigDecimal.valueOf(2), "PLATE", null, null, "PREPARING",
                LocalDateTime.now().minusMinutes(8));
        var ready = new OrderService.KitchenTicket(8L, 11L, 33L, "VIP 01", "Cua hấp",
                BigDecimal.ONE, "KG", null, null, "READY", LocalDateTime.now().minusMinutes(3));
        when(orders.kitchenBoard()).thenReturn(new OrderService.KitchenBoard(
                List.of(ticket), List.of(preparing), List.of(ready)));
        mvc.perform(get("/kitchen").with(user("kitchen").roles("KITCHEN"))
                .flashAttr("errorMessage", "Món đã đổi trạng thái"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tôm hùm")))
                .andExpect(content().string(containsString("Bàn")))
                .andExpect(content().string(containsString("phút chờ")))
                .andExpect(content().string(containsString("data-app-toast=\"error\"")))
                .andExpect(content().string(containsString("Món đã đổi trạng thái")))
                .andExpect(content().string(containsString("Bắt đầu chế biến")))
                .andExpect(content().string(containsString("Báo món sẵn sàng")))
                .andExpect(content().string(containsString("Chờ nhân viên nhận món")));
        mvc.perform(get("/kitchen/board").with(user("kitchen").roles("KITCHEN")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Tôm hùm")));
        mvc.perform(get("/kitchen").with(user("waiter").roles("WAITER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/kitchen/sessions/7/orders/10/items/31/status")
                .with(user("kitchen").roles("KITCHEN")).param("target", "PREPARING"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/kitchen/sessions/7/orders/10/items/31/status")
                .with(user("waiter").roles("WAITER")).with(csrf()).param("target", "PREPARING"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/kitchen/sessions/7/orders/10/items/31/status")
                .with(user("kitchen").roles("KITCHEN")).with(csrf()).param("target", "PREPARING"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/kitchen/sessions/7/orders/10/items/31/status")
                .with(user("kitchen").roles("KITCHEN")).with(csrf()).param("target", "SERVED"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void cashierCanRenderBillListIssueDetailAndPrint() throws Exception {
        when(bills.recent()).thenReturn(List.of());
        when(bills.awaitingBills()).thenReturn(List.of(Map.of("SESSION_ID", 7L,
                "NUMBER_OF_PEOPLE", 2, "TABLE_NAMES", "VIP 02")));
        mvc.perform(get("/bills").with(user("cashier").roles("CASHIER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("VIP 02")));
        var line = new BillService.Line("Tôm hùm", new BigDecimal("1.8"), "KG",
                new BigDecimal("2850000"), new BigDecimal("5130000"), "SERVED");
        when(bills.preview(7L)).thenReturn(new BillService.Preview(Map.of("SESSION_ID", 7L,
                "STATUS", "ACTIVE", "NUMBER_OF_PEOPLE", 2, "TABLE_NAMES", "VIP 02"),
                List.of(line), new BigDecimal("5130000"), null, true));
        mvc.perform(get("/sessions/7/bill/new").with(user("cashier").roles("CASHIER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Điều chỉnh hóa đơn")));
        var bill = Map.<String, Object>ofEntries(
                Map.entry("BILL_ID", 12L), Map.entry("SESSION_ID", 7L),
                Map.entry("TABLE_NAMES", "VIP 02"), Map.entry("EMPLOYEE_NAME", "Thu ngân"),
                Map.entry("SESSION_STATUS", "ACTIVE"), Map.entry("STATUS", "ISSUED"),
                Map.entry("PAYMENT_STATUS", "UNPAID"), Map.entry("SUBTOTAL_AMOUNT", new BigDecimal("5130000")),
                Map.entry("DISCOUNT_AMOUNT", BigDecimal.ZERO), Map.entry("TAX_AMOUNT", BigDecimal.ZERO),
                Map.entry("SERVICE_CHARGE_AMOUNT", BigDecimal.ZERO), Map.entry("FINAL_AMOUNT", new BigDecimal("5130000")));
        when(bills.detail(12L)).thenReturn(new BillService.Detail(bill, List.of(line), List.of(),
                BigDecimal.ZERO, new BigDecimal("5130000")));
        mvc.perform(get("/bills/12").with(user("cashier").roles("CASHIER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Xác nhận thu tiền")))
                .andExpect(content().string(containsString("5.130.000")));
        mvc.perform(get("/bills/12/print").with(user("cashier").roles("CASHIER")))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Cảm ơn quý khách")));
    }

    @Test
    void billRoutesRequireCashierRoleAndCsrf() throws Exception {
        mvc.perform(get("/bills").with(user("waiter").roles("WAITER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/sessions/7/bill/new").with(user("waiter").roles("WAITER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/sessions/7/bill").with(user("waiter").roles("WAITER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/sessions/7/bill").with(user("cashier").roles("CASHIER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/bills/12/payments").with(user("cashier").roles("CASHIER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/bills/12/payments").with(user("waiter").roles("WAITER")).with(csrf()))
                .andExpect(status().isForbidden());
        when(bills.issue(eq(7L), any(), any())).thenReturn(12L);
        mvc.perform(post("/sessions/7/bill").with(user("cashier").roles("CASHIER")).with(csrf())
                .param("discountAmount", "0").param("taxAmount", "0").param("serviceChargeAmount", "0"))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/bills/12/payments").with(user("cashier").roles("CASHIER")).with(csrf())
                .param("amount", "1000").param("paymentMethod", "CASH")
                .param("requestKey", java.util.UUID.randomUUID().toString()))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void managerSeesRevenueFromSuccessfulPayments() throws Exception {
        when(reports.calculate(any(LocalDate.class), any(LocalDate.class))).thenReturn(
                new ReportService.Report(BigDecimal.valueOf(1250000), 2, 3, BigDecimal.valueOf(625000),
                        List.of(Map.of("REPORT_DATE", "05/12/2026", "TOTAL", BigDecimal.valueOf(1250000))),
                        List.of(Map.of("METHOD", "CASH", "TOTAL", BigDecimal.valueOf(1250000))),
                        List.of(), List.of(), null));
        mvc.perform(get("/reports").param("from", "2026-12-01").param("through", "2026-12-06")
                .with(user("manager").roles("MANAGER")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Doanh thu đã thu")))
                .andExpect(content().string(containsString("05/12/2026")));
    }

    @Test
    void categoryWritesRequireManagerRoleAndCsrf() throws Exception {
        mvc.perform(post("/categories").param("categoryName", "Hải sản")
                .with(user("waiter").roles("WAITER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/categories").param("categoryName", "Hải sản")
                .with(user("manager").roles("MANAGER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/categories").param("categoryName", "Hải sản")
                .with(user("manager").roles("MANAGER")).with(csrf()))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void futureBusinessWritesRequireRoleAndCsrf() throws Exception {
        mvc.perform(post("/sessions").with(user("cashier").roles("CASHIER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/orders").with(user("cashier").roles("CASHIER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/bills/1/pay").with(user("waiter").roles("WAITER")).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post("/sessions").with(user("waiter").roles("WAITER")))
                .andExpect(status().isForbidden());
        mvc.perform(post("/tables").with(user("waiter").roles("WAITER")).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    void diagnosticApiIsDisabledOutsideDemoProfile() throws Exception {
        mvc.perform(get("/api/test-db").with(user("manager").roles("MANAGER")))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/test-db").with(user("waiter").roles("WAITER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/unknown").with(user("admin").roles("ADMIN")))
                .andExpect(status().isForbidden());
    }
}
