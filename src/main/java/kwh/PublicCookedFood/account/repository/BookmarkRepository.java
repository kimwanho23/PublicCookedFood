package kwh.PublicCookedFood.account.repository;

import kwh.PublicCookedFood.food.entity.Recipe_INFO;
import kwh.PublicCookedFood.account.domain.Bookmark;
import kwh.PublicCookedFood.account.domain.Account;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface BookmarkRepository extends JpaRepository<Bookmark, Long> {

   @Query("SELECT DISTINCT b FROM Bookmark b " +
           "JOIN FETCH b.recipeID " +
           "WHERE b.account.id = :accountId")
   List<Bookmark> findBookmarksByAccountId(@Param("accountId") Long accountId);

   long deleteByAccountAndRecipeID(Account account, Recipe_INFO recipeID);

   boolean existsByAccountAndRecipeID(Account account, Recipe_INFO recipeID);

   Optional<Bookmark> findByAccountAndRecipeID(Account account, Recipe_INFO recipeID);

   /**
    * 유니크 제약 충돌을 예외 없이 무시하는 원자적 삽입. 신규 삽입이면 1, 이미 있으면 0을 반환한다.
    * recipeRowNum은 Recipe_INFO의 PK(row_NUM)다.
    */
   @Modifying(flushAutomatically = true)
   @Query(value = "INSERT IGNORE INTO bookmark (recipe_ID, account_id) VALUES (:recipeRowNum, :accountId)", nativeQuery = true)
   int insertIfAbsent(@Param("accountId") Long accountId, @Param("recipeRowNum") Long recipeRowNum);

   /**
    * 잠금 읽기(현재 읽기). REPEATABLE READ에서 다른 트랜잭션이 방금 커밋한 행도 조회된다.
    */
   @Lock(LockModeType.PESSIMISTIC_WRITE)
   @Query("SELECT b FROM Bookmark b WHERE b.account.id = :accountId AND b.recipeID.rowNUM = :recipeRowNum")
   Optional<Bookmark> findForUpdate(@Param("accountId") Long accountId, @Param("recipeRowNum") Long recipeRowNum);
}
