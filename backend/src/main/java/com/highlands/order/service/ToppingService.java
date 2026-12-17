
package com.highlands.order.service;

import com.highlands.order.dto.ToppingRequest;
import com.highlands.order.dto.ToppingResponse;
import com.highlands.order.exception.ResourceNotFoundException;
import com.highlands.order.model.Topping;
import com.highlands.order.repository.ToppingRepository;

import org.springframework.stereotype.Service;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@Transactional(readOnly = true)
public class ToppingService {

    private final ToppingRepository toppingRepository;

    // Khoi tao ToppingRepository
    public ToppingService(ToppingRepository toppingRepository) {
        this.toppingRepository = toppingRepository;
    }

    // Lay danh sach tat ca topping
    public List<ToppingResponse> getAllToppings() {

        // Lay toan bo topping tu database
        List<Topping> toppingList = toppingRepository.findAll();

        // Tao danh sach ket qua tra ve
        List<ToppingResponse> responseList = toppingList.stream()
                .map(topping -> {
                    ToppingResponse response = ToppingResponse.from(topping);
                    return response;
                })
                .toList();

        return responseList;
    }

    // Them topping moi
    @Transactional
    @PreAuthorize("hasAuthority('CATALOG_WRITE')")
    public ToppingResponse create(ToppingRequest request) {

        // Lay ten topping va loai bo khoang trang o hai dau
        String toppingName = request.name().trim();

        // Lay gia topping tu request
        var toppingPrice = request.price();

        // Tao doi tuong topping moi
        Topping topping = Topping.builder()
                .name(toppingName)
                .price(toppingPrice)
                .build();

        // Luu topping vao database
        Topping savedTopping = toppingRepository.save(topping);

        // Chuyen doi tuong topping thanh response
        ToppingResponse response = ToppingResponse.from(savedTopping);

        return response;
    }

    // Cap nhat thong tin topping
    @Transactional
    @PreAuthorize("hasAuthority('CATALOG_WRITE')")
    public ToppingResponse update(Long id, ToppingRequest request) {

        // Tim topping theo ID
        Topping topping = toppingRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy topping ID: " + id
                ));

        // Lay ten topping moi
        String newName = request.name().trim();

        // Lay gia topping moi
        var newPrice = request.price();

        // Cap nhat ten topping
        topping.setName(newName);

        // Cap nhat gia topping
        topping.setPrice(newPrice);

        // Chuyen topping sau khi cap nhat thanh response
        ToppingResponse response = ToppingResponse.from(topping);

        return response;
    }

    // Xoa topping theo ID
    @Transactional
    @PreAuthorize("hasAuthority('CATALOG_WRITE')")
    public void delete(Long id) {

        // Xoa topping khoi database theo ID
        toppingRepository.deleteById(id);
    }
}
