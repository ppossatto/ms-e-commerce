package com.ppossatto.catalog.adapter.out.persistence;

import com.ppossatto.catalog.domain.model.ImageType;
import com.ppossatto.catalog.domain.model.ProductDetails.Image;
import com.ppossatto.catalog.domain.port.out.ProductImageRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

@Component
class ProductImagePersistenceAdapter implements ProductImageRepository {

    private final JdbcClient db;

    ProductImagePersistenceAdapter(JdbcClient db) {
        this.db = db;
    }

    @Override
    public List<Image> findAll(UUID productId) {
        return ProductImages.findAll(db, productId);
    }

    @Override
    public void add(UUID productId, Image image, ImageType type, long size) {
        db.sql("""
                   INSERT INTO product_image (id, product_id, object_key, content_type, size_bytes, position)
                   VALUES (?, ?, ?, ?, ?, ?)
                   """)
                .params(image.id(), productId, image.objectKey(), type.contentType(), size, image.position())
                .update();
    }

    @Override
    public void delete(UUID productId, Image image) {
        db.sql("DELETE FROM product_image WHERE id = ?").param(image.id()).update();
        db.sql("UPDATE product_image SET position = position - 1 WHERE product_id = ? AND position > ?")
                .params(productId, image.position())
                .update();
    }
}
