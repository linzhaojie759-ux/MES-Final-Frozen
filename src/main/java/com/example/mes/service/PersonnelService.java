package com.example.mes.service;

import com.example.mes.common.BusinessException;
import com.example.mes.entity.EmployeeShift;
import com.example.mes.mapper.PersonnelMapper;
import com.example.mes.mapper.ShiftMapper;
import com.example.mes.mapper.WorkReportMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.Objects;

@Service
public class PersonnelService {
    private final PersonnelMapper personnel;
    private final ShiftMapper shifts;
    private final WorkReportMapper reports;

    public PersonnelService(PersonnelMapper personnel, ShiftMapper shifts, WorkReportMapper reports) {
        this.personnel = personnel;
        this.shifts = shifts;
        this.reports = reports;
    }

    @Transactional
    public Long create(String number, String name) {
        personnel.create(number, name);
        return personnel.idByNumber(number);
    }

    @Transactional
    public EmployeeShift assign(Long employeeId, Long shiftId, LocalDate day) {
        var shift = shifts.selectById(shiftId);
        if (!Objects.equals(personnel.active(employeeId), 1)
                || shift == null || !Objects.equals(shift.getEnabled(), 1)) {
            throw new BusinessException("员工或班次不可用");
        }
        var start = day.atTime(shift.getStartTime());
        var end = day.atTime(shift.getEndTime());
        if (!end.isAfter(start)) end = end.plusDays(1);
        personnel.assign(employeeId, shiftId, day, start, end);
        return reports.shift(personnel.assignmentId(employeeId, shiftId, day));
    }
}
