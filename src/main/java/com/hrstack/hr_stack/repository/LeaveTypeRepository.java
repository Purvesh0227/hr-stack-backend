package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.LeaveType;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LeaveTypeRepository extends JpaRepository<LeaveType, String> {
}