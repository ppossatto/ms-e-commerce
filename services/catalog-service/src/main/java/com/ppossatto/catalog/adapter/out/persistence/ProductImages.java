package com.ppossatto.catalog.adapter.out.persistence;

import com.ppossatto.catalog.domain.model.ProductDetails.Image;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.simple.JdbcClient;

/** SQL of the images, for the queries of the admin and of the store. */
final class ProductImages {

    static final String MAIN_IMAGE_COLUMNS = "image.id AS image_id, image.object_key, image.position ";

    static final String JOIN_MAIN_IMAGE = """
            LEFT JOIN LATERAL (
                SELECT i.id, i.object_key, i.position FROM product_image i
                WHERE i.product_id = p.id ORDER BY i.position LIMIT 1) image ON TRUE
            """;

    private ProductImages() {}

    /** Empty when the product has no images. */
    static List<Image> mainImage(ResultSet row) throws SQLException {
        UUID id = row.getObject("image_id", UUID.class);
        return id == null ? List.of() : List.of(new Image(id, row.getString("object_key"), row.getInt("position")));
    }

    static List<Image> findAll(JdbcClient db, UUID productId) {
        return db.sql("SELECT id, object_key, position FROM product_image WHERE product_id = ? ORDER BY position")
                .param(productId)
                .query(Image.class)
                .list();
    }
}
