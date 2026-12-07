package com.example.QLPT.Repository;

import com.example.QLPT.Enity.SmartCardKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface SmartCardKeyRepository extends JpaRepository<SmartCardKey, Long> {
    Optional<SmartCardKey> findByCardUid(String cardUid);
}
