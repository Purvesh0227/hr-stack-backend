package com.hrstack.hr_stack.controller;

import com.hrstack.hr_stack.dto.HolidayDtos.HolidayRequest;
import com.hrstack.hr_stack.dto.HolidayDtos.HolidayResponse;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.service.HolidayService;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/employee/holidays")
@Tag(name = "Holidays")
@SecurityRequirement(name = "bearerAuth")
public class HolidayController {

    private final HolidayService holidayService;

    public HolidayController(HolidayService holidayService) {
        this.holidayService = holidayService;
    }

    // Admin + Employee: list (paged)
    @GetMapping
    public ResponseEntity<PageResponse<HolidayResponse>> list(
            Authentication authentication,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(defaultValue = "") String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {

        return ResponseEntity.ok(
                holidayService.list(authentication.getName(),
                        fromDate, toDate, search, page, size));
    }

    // Admin + Employee: upcoming holidays (dashboard card)
    @GetMapping("/upcoming")
    public ResponseEntity<List<HolidayResponse>> upcoming(
            Authentication authentication,
            @RequestParam(defaultValue = "5") int limit) {

        return ResponseEntity.ok(
                holidayService.upcoming(authentication.getName(), limit));
    }

    // Admin only: write
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping
    public ResponseEntity<HolidayResponse> create(
            Authentication authentication,
            @RequestBody HolidayRequest request) {

        return ResponseEntity.ok(
                holidayService.create(authentication.getName(), request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @PutMapping("/{id}")
    public ResponseEntity<HolidayResponse> update(
            Authentication authentication,
            @PathVariable UUID id,
            @RequestBody HolidayRequest request) {

        return ResponseEntity.ok(
                holidayService.update(authentication.getName(), id, request));
    }

    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            Authentication authentication,
            @PathVariable UUID id) {

        holidayService.delete(authentication.getName(), id);
        return ResponseEntity.noContent().build();
    }
}