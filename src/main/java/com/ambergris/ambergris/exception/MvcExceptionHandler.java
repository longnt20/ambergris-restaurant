package com.ambergris.ambergris.exception;

import com.ambergris.ambergris.controller.AccountController;
import com.ambergris.ambergris.controller.AdminPageController;
import com.ambergris.ambergris.controller.AuthPageController;
import com.ambergris.ambergris.controller.BillController;
import com.ambergris.ambergris.controller.CategoryController;
import com.ambergris.ambergris.controller.CustomerController;
import com.ambergris.ambergris.controller.EmployeeController;
import com.ambergris.ambergris.controller.MenuItemController;
import com.ambergris.ambergris.controller.KitchenController;
import com.ambergris.ambergris.controller.OrderController;
import com.ambergris.ambergris.controller.ReservationController;
import com.ambergris.ambergris.controller.SessionController;
import com.ambergris.ambergris.controller.TableController;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;

@ControllerAdvice(assignableTypes = {
        AccountController.class, AdminPageController.class, AuthPageController.class, BillController.class,
        CategoryController.class, CustomerController.class, EmployeeController.class, MenuItemController.class,
        KitchenController.class,
        OrderController.class, ReservationController.class, SessionController.class, TableController.class
})
public class MvcExceptionHandler {
    private static final Logger log = LoggerFactory.getLogger(MvcExceptionHandler.class);

    @ExceptionHandler(ResourceNotFoundException.class)
    @ResponseStatus(HttpStatus.NOT_FOUND)
    public String notFound(ResourceNotFoundException ex) {
        return "error/404";
    }

    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public String databaseFailure(DataAccessException ex) {
        log.error("Unhandled database access failure in MVC request", ex);
        return "error/500";
    }
}
