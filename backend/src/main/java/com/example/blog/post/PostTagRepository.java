package com.example.blog.post;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PostTagRepository extends JpaRepository<PostTag, Long> {
    Optional<PostTag> findByNormalizedName(String normalizedName);

    void deleteByNormalizedName(String normalizedName);
}
