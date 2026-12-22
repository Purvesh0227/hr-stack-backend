package com.hrstack.hr_stack.repository;

import com.hrstack.hr_stack.entity.KnowledgeChunk;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Modifying;
import jakarta.transaction.Transactional;

import java.util.List;

public interface KnowledgeChunkRepository extends JpaRepository<KnowledgeChunk, Long> {

    @Query(value = """
            SELECT id, content, source,
                   (1 - (embedding <=> CAST(:embedding AS vector))) AS similarity
            FROM knowledge_chunks
            WHERE :role = ANY(string_to_array(roles, ','))
            ORDER BY embedding <=> CAST(:embedding AS vector)
            LIMIT :topK
            """, nativeQuery = true)
    List<Object[]> findTopKSimilar(@Param("embedding") String embedding,
                                   @Param("topK") int topK,
                                   @Param("role") String role);

    @Modifying
    @Transactional
    @Query(value = """
        INSERT INTO knowledge_chunks (content, embedding, source, created_at, roles)
        VALUES (:content, CAST(:embedding AS vector), :source, :createdAt, :roles)
        """, nativeQuery = true)
    void insertChunk(@Param("content") String content,
                     @Param("embedding") String embedding,
                     @Param("source") String source,
                     @Param("createdAt") long createdAt,
                     @Param("roles") String roles);
}