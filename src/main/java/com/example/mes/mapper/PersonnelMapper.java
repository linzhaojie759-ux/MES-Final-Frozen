package com.example.mes.mapper;

import org.apache.ibatis.annotations.*;

import java.time.LocalDate;
import java.time.LocalDateTime;

public interface PersonnelMapper {
    @Insert("INSERT INTO mes_employee (employee_no, employee_name) VALUES (#{number}, #{name})")
    int create(@Param("number") String number, @Param("name") String name);

    @Select("SELECT id FROM mes_employee WHERE employee_no = #{number}")
    Long idByNumber(String number);

    @Select("SELECT active FROM mes_employee WHERE id = #{id}")
    Integer active(Long id);

    @Insert("""
            INSERT INTO mes_employee_shift (employee_id, shift_id, business_date, starts_at, ends_at)
            VALUES (#{employee}, #{shift}, #{date}, #{startsAt}, #{endsAt})
            """)
    int assign(@Param("employee") Long employeeId, @Param("shift") Long shiftId,
               @Param("date") LocalDate businessDate, @Param("startsAt") LocalDateTime startsAt,
               @Param("endsAt") LocalDateTime endsAt);

    @Select("""
            SELECT id FROM mes_employee_shift WHERE employee_id = #{employee}
              AND shift_id = #{shift} AND business_date = #{date}
            """)
    Long assignmentId(@Param("employee") Long employeeId, @Param("shift") Long shiftId,
                      @Param("date") LocalDate businessDate);
}
