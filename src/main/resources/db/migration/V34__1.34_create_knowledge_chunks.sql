-- Ensure pgvector extension exists
CREATE EXTENSION IF NOT EXISTS vector;

-- Knowledge chunks for RAG chatbot
CREATE TABLE knowledge_chunks (
                                  id          BIGSERIAL PRIMARY KEY,
                                  content     TEXT        NOT NULL,
                                  embedding   VECTOR(768) NOT NULL,
                                  source      VARCHAR(255),
                                  created_at  BIGINT      NOT NULL DEFAULT (EXTRACT(EPOCH FROM NOW()) * 1000)::BIGINT
);

-- index for cosine similarity search
CREATE INDEX idx_knowledge_chunks_embedding
    ON knowledge_chunks
    USING hnsw (embedding vector_cosine_ops);