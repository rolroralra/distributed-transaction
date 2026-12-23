package com.example.twopc.product.infrastructure;

import com.example.twopc.product.domain.Product;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<Product, Long> {

}
