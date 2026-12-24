package com.hrstack.hr_stack.service;

import com.hrstack.hr_stack.dto.HolidayDtos.HolidayRequest;
import com.hrstack.hr_stack.dto.HolidayDtos.HolidayResponse;
import com.hrstack.hr_stack.dto.PageResponse;
import com.hrstack.hr_stack.entity.Employee;
import com.hrstack.hr_stack.entity.Holiday;
import com.hrstack.hr_stack.exception.AccessDeniedException;
import com.hrstack.hr_stack.exception.BadRequestException;
import com.hrstack.hr_stack.exception.ResourceNotFoundException;
import com.hrstack.hr_stack.repository.EmployeeRepository;
import com.hrstack.hr_stack.repository.HolidayRepository;
import com.hrstack.hr_stack.util.SearchUtils;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@Service
public class HolidayService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final int MAX_SEARCH_LENGTH = 50;

    private final HolidayRepository holidayRepository;
    private final EmployeeRepository employeeRepository;

    public HolidayService(HolidayRepository holidayRepository,
                          EmployeeRepository employeeRepository) {
        this.holidayRepository = holidayRepository;
        this.employeeRepository = employeeRepository;
    }

    // =========================================================
    // READ (ADMIN + EMPLOYEE) — org-scoped
    // =========================================================
    public PageResponse<HolidayResponse> list(String callerEmail,
                                              LocalDate fromDate,
                                              LocalDate toDate,
                                              String search,
                                              int page,
                                              int size) {

        Employee caller = requireCaller(callerEmail);
        UUID orgId = requireOrg(caller);

        String term = search == null ? "" : search.trim();
        if (term.length() > MAX_SEARCH_LENGTH) {
            term = term.substring(0, MAX_SEARCH_LENGTH);
        }

        Pageable pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE)
        );

        Page<Holiday> result = holidayRepository.searchForOrg(
                orgId, fromDate, toDate,
                SearchUtils.toLikePattern(term), pageable);

        return PageResponse.from(result.map(HolidayResponse::of));
    }

    /** Next N upcoming holidays (today onward) for the dashboard card. */
    public List<HolidayResponse> upcoming(String callerEmail, int limit) {

        Employee caller = requireCaller(callerEmail);
        UUID orgId = requireOrg(caller);

        LocalDate today = LocalDate.now();
        LocalDate horizon = today.plusMonths(6);

        return holidayRepository
                .findByOrganizationIdAndHolidayDateBetweenOrderByHolidayDateAsc(
                        orgId, today, horizon)
                .stream()
                .limit(Math.max(0, limit))
                .map(HolidayResponse::of)
                .toList();
    }

    // =========================================================
    // WRITE (ADMIN) — org-scoped
    // =========================================================
    public HolidayResponse create(String callerEmail, HolidayRequest request) {

        Employee caller = requireCaller(callerEmail);
        if (!isAdmin(caller)) {
            throw new AccessDeniedException("Access denied. You are not Admin");
        }
        UUID orgId = requireOrg(caller);

        if (request == null || request.holidayDate() == null) {
            throw new BadRequestException("holidayDate is required");
        }
        if (request.name() == null || request.name().isBlank()) {
            throw new BadRequestException("name is required");
        }
        String name = request.name().trim();
        if (name.length() > 120) {
            throw new BadRequestException("name must be 120 characters or less");
        }

        if (holidayRepository.existsByOrganizationIdAndHolidayDate(
                orgId, request.holidayDate())) {
            throw new BadRequestException(
                    "A holiday already exists for " + request.holidayDate());
        }

        long now = System.currentTimeMillis();

        Holiday h = new Holiday();
        h.setOrganizationId(orgId);
        h.setHolidayDate(request.holidayDate());
        h.setName(name);
        h.setCreatedBy(caller.getId());
        h.setCreatedOn(now);

        return HolidayResponse.of(holidayRepository.save(h));
    }

    public HolidayResponse update(String callerEmail, UUID id, HolidayRequest request) {

        Employee caller = requireCaller(callerEmail);
        if (!isAdmin(caller)) {
            throw new AccessDeniedException("Access denied. You are not Admin");
        }
        UUID orgId = requireOrg(caller);

        Holiday h = holidayRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Holiday not found"));

        if (request == null || request.holidayDate() == null) {
            throw new BadRequestException("holidayDate is required");
        }
        if (request.name() == null || request.name().isBlank()) {
            throw new BadRequestException("name is required");
        }
        String name = request.name().trim();
        if (name.length() > 120) {
            throw new BadRequestException("name must be 120 characters or less");
        }

        boolean dateChanged = !h.getHolidayDate().equals(request.holidayDate());
        if (dateChanged && holidayRepository.existsByOrganizationIdAndHolidayDate(
                orgId, request.holidayDate())) {
            throw new BadRequestException(
                    "A holiday already exists for " + request.holidayDate());
        }

        h.setHolidayDate(request.holidayDate());
        h.setName(name);
        h.setUpdatedOn(System.currentTimeMillis());

        return HolidayResponse.of(holidayRepository.save(h));
    }

    public void delete(String callerEmail, UUID id) {

        Employee caller = requireCaller(callerEmail);
        if (!isAdmin(caller)) {
            throw new AccessDeniedException("Access denied. You are not Admin");
        }
        UUID orgId = requireOrg(caller);

        Holiday h = holidayRepository.findByIdAndOrganizationId(id, orgId)
                .orElseThrow(() -> new ResourceNotFoundException("Holiday not found"));

        holidayRepository.delete(h);
    }

    // =========================================================
    // INTERNAL helpers used by Attendance + Salary
    // =========================================================

    /** True when the given org has a holiday on the given date. */
    public boolean isHoliday(UUID orgId, LocalDate date) {
        if (orgId == null || date == null) {
            return false;
        }
        return holidayRepository.existsByOrganizationIdAndHolidayDate(orgId, date);
    }

    /** All holiday dates in the given org/month. Used by salary working-day calc. */
    public java.util.Set<LocalDate> holidayDatesInMonth(UUID orgId, java.time.YearMonth month) {
        if (orgId == null || month == null) {
            return java.util.Set.of();
        }
        LocalDate from = month.atDay(1);
        LocalDate to = month.atEndOfMonth();
        return holidayRepository
                .findByOrganizationIdAndHolidayDateBetweenOrderByHolidayDateAsc(orgId, from, to)
                .stream()
                .map(Holiday::getHolidayDate)
                .collect(java.util.stream.Collectors.toSet());
    }

    // =========================================================
    // helpers
    // =========================================================
    private Employee requireCaller(String email) {
        return employeeRepository.findByEmail(email)
                .orElseThrow(() -> new ResourceNotFoundException("Employee not found"));
    }

    private UUID requireOrg(Employee employee) {
        UUID orgId = employee.getOrganizationId();
        if (orgId == null) {
            throw new BadRequestException("No organization linked to this account");
        }
        return orgId;
    }

    private boolean isAdmin(Employee employee) {
        return "ADMIN".equalsIgnoreCase(employee.getRole());
    }
}