package io.github.valen1022.expensetracker.category;

import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    long countByUserId(Long userId);
}
