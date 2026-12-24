package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.LeaveBalance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LeaveBalanceRepository extends JpaRepository<LeaveBalance, UUID> {

    Optional<LeaveBalance> findByEmployeeIdAndYearAndLeaveType(
            UUID employeeId, int year, String leaveType);

    List<LeaveBalance> findByEmployeeIdAndYear(UUID employeeId, int year);

    List<LeaveBalance> findByOrganizationIdAndYear(UUID organizationId, int year);
}