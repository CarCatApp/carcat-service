package com.carland.carland_service.repository;

import com.carland.carland_service.entity.Car;
import com.carland.carland_service.entity.Customer;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/**
 * tr: Car entity'si için JPA repository; araçları VIN, plaka, müşteri ve id'ye göre sorgular.
 * en: JPA repository for the Car entity; queries cars by VIN, plate number, customer and id.
 */
public interface CarRepository extends JpaRepository<Car, Long>, JpaSpecificationExecutor<Car> {

    /** tr: VIN'e göre aracı bulur. / en: Finds a car by VIN. */
    Car findByVin(String vin);

    /** tr: Plaka numarasına göre (büyük/küçük harf duyarsız) aracı bulur. / en: Finds a car by plate number (case-insensitive). */
    Optional<Car> findByPlateNumberIgnoreCase(String plateNumber);

    /**
     * tr: VIN büyük/küçük harf duymaz. IDDA add mevcut satırın VIN metnini değiştirmez.
     * en: VIN match ignores case. An IDDA add does not rewrite the stored VIN text.
     */
    @Query("SELECT c FROM Car c WHERE upper(c.vin) = upper(:vin)")
    List<Car> findAllByVinIgnoreCase(@Param("vin") String vin);

    /**
     * tr: Tire/boşluk yok sayılarak VIN eşler. {@code C11-437527} ile {@code C11437527} aynıdır.
     * en: Matches VIN ignoring dashes and spaces. {@code C11-437527} equals {@code C11437527}.
     */
    @Query(value = """
            SELECT * FROM cars
            WHERE upper(replace(replace(coalesce(vin, ''), '-', ''), ' ', '')) = :vinKey
            """, nativeQuery = true)
    List<Car> findAllByVinKey(@Param("vinKey") String vinKey);

    /**
     * tr: Aynı VIN anahtarı + sahip. Hyper pad / tire farkı {@code vinKey} tarafında çözülür.
     * en: Same VIN key + owner. Hyper pad / dash differences are resolved in {@code vinKey}.
     */
    @Query(value = """
            SELECT * FROM cars
            WHERE upper(replace(replace(coalesce(vin, ''), '-', ''), ' ', '')) = :vinKey
              AND customer_id = :customerId
            """, nativeQuery = true)
    List<Car> findAllByVinKeyAndCustomerId(@Param("vinKey") String vinKey, @Param("customerId") Long customerId);

    /**
     * tr: Plaka anahtarı: büyük harf, boşluk, tire ve nokta yok. 77-BU-669 ile 77BU669 aynıdır.
     * en: Plate key: upper case, no space, dash or dot. 77-BU-669 and 77BU669 match.
     */
    @Query(value = """
            SELECT * FROM cars
            WHERE upper(replace(replace(replace(coalesce(plate_number, ''), '-', ''), ' ', ''), '.', '')) = :plateKey
            """, nativeQuery = true)
    List<Car> findByPlateKey(@Param("plateKey") String plateKey);

    /** tr: Müşteriye ait tüm araçları listeler. / en: Lists all cars of a customer. */
    List<Car> findAllByCustomer(Customer customer);

    /** tr: Araçları sayfalı olarak listeler. / en: Lists cars with pagination. */
    Page<Car> findAll(Pageable pageable);

    /** tr: Araç id'sine göre aracı bulur. / en: Finds a car by car id. */
    Car findByCarId(Long carId);

    /** tr: Bir neçə carId üçün toplu oxu (inbox N+1 əvəzi). / en: Batch load by car ids (inbox N+1 fix). */
    List<Car> findByCarIdIn(Collection<Long> carIds);

    /** tr: Araç id'si ve müşteriye göre aracı bulur. / en: Finds a car by car id and customer. */
    Car findByCarIdAndCustomer(Long carId, Customer customer);

    /** tr: Tüm araçları müşterileriyle birlikte (join fetch) getirir. / en: Fetches all cars together with their customers (join fetch). */
    @Query("SELECT c FROM Car c JOIN FETCH c.customer")
    List<Car> findAllWithCustomer();

    /** tr: Verilən istifadəçilərin arabaları, sahibi ilə. / en: Cars of the given users, with the owner. */
    @Query("SELECT c FROM Car c JOIN FETCH c.customer WHERE c.customer.userId IN :userIds")
    List<Car> findWithCustomerByUserIds(@Param("userIds") Collection<Long> userIds);

    /** tr: Müşterinin araçlarını oluşturulma tarihine göre azalan sırada listeler. / en: Lists a customer's cars ordered by creation date descending. */
    List<Car> findAllByCustomerOrderByCreatedAtDesc(Customer customer);

    /** tr: VIN ve müşteriye göre aracı bulur. / en: Finds a car by VIN and customer. */
    Car findByVinAndCustomer(String vin, Customer customer);

    /** tr: Müşteri kullanıcı id'sine göre araçları listeler. / en: Lists cars by customer user id. */
    List<Car> findByCustomer_UserId(Long userId);

    List<Car> findByBusinessCustomerIdOrderByCreatedAtDesc(Long businessCustomerId);

    Page<Car> findByBusinessCustomerIdOrderByCreatedAtDesc(Long businessCustomerId, Pageable pageable);

    Car findByCarIdAndBusinessCustomerId(Long carId, Long businessCustomerId);

    Car findByVinAndBusinessCustomerId(String vin, Long businessCustomerId);

    /** tr: Müşteri kullanıcı id'sine göre araçları sayfalı listeler. / en: Lists cars by customer user id with pagination. */
    Page<Car> findByCustomer_UserId(Long userId, Pageable pageable);

    /** tr: Kayıtlı araçlarda geçen benzersiz marka adları. / en: Distinct brand names present on stored cars. */
    @Query("SELECT DISTINCT c.brand FROM Car c WHERE c.brand IS NOT NULL AND c.brand <> '' ORDER BY c.brand")
    List<String> findDistinctBrands();

    /**
     * tr: Bu rengi kullanan araç sahiplerinin user id'leri. Ad değişince onların carlist anahtarı düşer.
     * en: User ids of owners whose cars use this color. A renamed color drops those carlist keys.
     */
    @Query("SELECT DISTINCT c.customer.userId FROM Car c WHERE c.colorId = :colorId AND c.customer.userId IS NOT NULL")
    List<Long> findOwnerUserIdsByColorId(@Param("colorId") Long colorId);
}