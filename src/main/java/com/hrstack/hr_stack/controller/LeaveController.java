package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.LeaveDtos.*;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.service.LeaveService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/employee/leaves")
@Tag(name = "Leaves")
@SecurityRequirement(name = "bearerAuth")
public class LeaveController {

    private final LeaveService leaveService;

    public LeaveController(LeaveService leaveService) {
        this.leaveService = leaveService;
    }

    // ---------- Employee ----------

    @PreAuthorize("hasRole('EMPLOYEE')")
    @GetMapping("/balances")
    public ResponseEntity<List<LeaveBalanceResponse>> myBalances(Authentication auth) {
        return ResponseEntity.ok(leaveService.getMyBalances(auth.getName()));
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    @PostMapping
    public ResponseEntity<LeaveRequestResponse> apply(Authentication auth,
                                                      @RequestBody ApplyLeaveRequest req) {
        return ResponseEntity.ok(leaveService.apply(auth.getName(), req));
    }

    @PreAuthorize("hasRole('EMPLOYEE')")
    @GetMapping("/mine")
    public ResponseEntity<List<LeaveRequestResponse>> mine(Authentication auth) {
        return ResponseEntity.ok(leaveService.listMine(auth.getName()));
    }

    // ---------- Admin ----------

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<PageResponse<LeaveRequestResponse>> list(
            Authentication auth,
            @RequestParam(defaultValue = "PENDING") String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ResponseEntity.ok(leaveService.listForOrg(auth.getName(), status, page, size));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/approve")
    public ResponseEntity<LeaveRequestResponse> approve(
            Authentication auth, @PathVariable UUID id,
            @RequestBody(required = false) ReviewLeaveRequest req) {
        return ResponseEntity.ok(leaveService.approve(auth.getName(), id,
                req != null ? req : new ReviewLeaveRequest(null)));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{id}/reject")
    public ResponseEntity<LeaveRequestResponse> reject(
            Authentication auth, @PathVariable UUID id,
            @RequestBody(required = false) ReviewLeaveRequest req) {
        return ResponseEntity.ok(leaveService.reject(auth.getName(), id,
                req != null ? req : new ReviewLeaveRequest(null)));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/calendar")
    public ResponseEntity<List<CalendarEntry>> calendar(
            Authentication auth,
            @RequestParam int year,
            @RequestParam int month) {
        return ResponseEntity.ok(leaveService.calendarForMonth(auth.getName(), year, month));
    }
}