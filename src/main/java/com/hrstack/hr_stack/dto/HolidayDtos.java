package com.hrstack.hr_stack.dto;

import com.hrstack.hr_stack.entity.Holiday;

import java.time.LocalDate;
import java.util.UUID;

public final class HolidayDtos {

    private HolidayDtos() {}

    public record HolidayRequest(LocalDate holidayDate, String name) {}

    public record HolidayResponse(
            UUID id,
            UUID organizationId,
            LocalDate holidayDate,
            String name,
            UUID createdBy,
            Long createdOn,
            Long updatedOn) {

        public static HolidayResponse of(Holiday h) {
            return new HolidayResponse(
                    h.getId(),
                    h.getOrganizationId(),
                    h.getHolidayDate(),
                    h.getName(),
                    h.getCreatedBy(),
                    h.getCreatedOn(),
                    h.getUpdatedOn()
            );
        }
    }
}