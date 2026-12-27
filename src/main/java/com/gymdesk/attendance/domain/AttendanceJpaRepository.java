package com.gymdesk.attendance.domain;

import java.time.LocalDate;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AttendanceJpaRepository extends JpaRepository<AttendanceEntity, String> {

    boolean existsByMemberIdAndDate(String memberId, LocalDate date);

    List<AttendanceEntity> findByMemberIdOrderByTimestampUtcDesc(String memberId);

    @Query("""
            select a from AttendanceEntity a
            where a.organizationId = :orgId
              and a.date = :date
              and (:branchId is null or a.branchId = :branchId)
            order by a.timestampUtc desc
            """)
    List<AttendanceEntity> onDate(@Param("orgId") String orgId,
                                  @Param("date") LocalDate date,
                                  @Param("branchId") String branchId);

    @Query("""
            select a.date as day, count(a) as total from AttendanceEntity a
            where a.organizationId = :orgId and a.date >= :from and a.date <= :to
            group by a.date
            """)
    List<DayCount> dailyCounts(@Param("orgId") String orgId,
                               @Param("from") LocalDate from,
                               @Param("to") LocalDate to);

    /** Projection for the 7-day check-in series in reports. */
    interface DayCount {
        LocalDate getDay();
        long getTotal();
    }
}
