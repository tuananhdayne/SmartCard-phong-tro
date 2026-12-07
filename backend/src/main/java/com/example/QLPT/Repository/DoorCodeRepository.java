package com.example.QLPT.Repository;

import com.example.QLPT.Enity.DoorCode;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface DoorCodeRepository extends JpaRepository<DoorCode, Long> {
}
