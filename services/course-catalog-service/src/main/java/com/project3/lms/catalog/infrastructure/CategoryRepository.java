package com.project3.lms.catalog.infrastructure;

import java.util.List;

import com.project3.lms.catalog.domain.Category;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface CategoryRepository extends JpaRepository<Category, Long> {

    @Modifying
    @Query(value = "insert ignore into category (name) values (:name)", nativeQuery = true)
    void addIfMissing(String name);

    Category findByNameIgnoreCase(String name);

    /** Categories used by published courses. */
    @Query("""
            select cat.name from Category cat
            where exists (select 1 from Course c where c.category = cat and c.status = PUBLISHED)
            order by lower(cat.name)""")
    List<String> namesInUse();
}
