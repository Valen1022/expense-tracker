package io.github.valen1022.expensetracker.category;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    long countByUserId(Long userId);

    List<Category> findByUserIdOrderByIdAsc(Long userId);

    List<Category> findByUserIdAndTypeOrderByIdAsc(Long userId, CategoryType type);

    List<Category> findByUserIdAndArchivedFalseOrderByIdAsc(Long userId);

    List<Category> findByUserIdAndTypeAndArchivedFalseOrderByIdAsc(Long userId, CategoryType type);

    /** Empty for an unknown ID and for another user's ID alike. */
    Optional<Category> findByIdAndUserId(Long id, Long userId);

    /** Case-insensitive because the name column uses a case-insensitive collation. */
    boolean existsByUserIdAndTypeAndName(Long userId, CategoryType type, String name);

    boolean existsByUserIdAndTypeAndNameAndIdNot(Long userId, CategoryType type, String name, Long id);
}
