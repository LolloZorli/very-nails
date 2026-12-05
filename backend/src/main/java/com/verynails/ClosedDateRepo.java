package com.verynails;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;

public interface ClosedDateRepo extends JpaRepository<ClosedDate, LocalDate> {}
