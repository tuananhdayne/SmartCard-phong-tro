package com.example.QLPT.Repository;

import com.example.QLPT.Enity.ParcelLocker;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ParcelLockerRepository extends JpaRepository<ParcelLocker, Long> {

    @Query("select l from ParcelLocker l join fetch l.property p left join fetch l.tenant " +
            "where p.landlord.email = :email order by p.name, l.lockerNumber")
    List<ParcelLocker> findForLandlord(@Param("email") String email);

    @Query("select l from ParcelLocker l join fetch l.property p left join fetch l.tenant order by p.name, l.lockerNumber")
    List<ParcelLocker> findAllWithProperty();

    @Query("select l from ParcelLocker l join fetch l.property where l.tenant.id = :tenantId order by l.lockerNumber")
    List<ParcelLocker> findByTenantId(@Param("tenantId") Long tenantId);

    /** Tủ của người thuê trong đúng khu trọ của thẻ. */
    @Query("select l from ParcelLocker l where l.tenant.id = :tenantId and l.property.id = :propertyId order by l.lockerNumber")
    List<ParcelLocker> findForTenantInProperty(@Param("tenantId") Long tenantId, @Param("propertyId") Long propertyId);

    boolean existsByPropertyIdAndLockerNumber(Long propertyId, String lockerNumber);

    Optional<ParcelLocker> findById(Long id);
}
