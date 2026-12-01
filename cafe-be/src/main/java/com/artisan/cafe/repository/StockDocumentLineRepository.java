package com.artisan.cafe.repository;

import com.artisan.cafe.model.StockDocumentLine;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StockDocumentLineRepository extends JpaRepository<StockDocumentLine, Long> {

    List<StockDocumentLine> findByDocumentIdOrderByIdAsc(long documentId);

    void deleteByDocumentId(long documentId);
}
