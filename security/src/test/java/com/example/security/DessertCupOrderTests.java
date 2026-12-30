package com.example.security;

import com.example.security.model.Item;
import com.example.security.model.Order;
import com.example.security.model.OrderItem;
import com.example.security.repository.DeliveryRepository;
import com.example.security.repository.OrderRepository;
import com.example.security.service.ItemService;
import com.example.security.service.OrderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.*;

// Dessert cups: the first add of a kind puts the minimum batch (10) in the cart,
// each further add is one more, and removing at the minimum drops the whole line.
class DessertCupOrderTests {

    private OrderRepository orders;
    private ItemService items;
    private OrderService service;

    private static Item item(int id, String category, Integer stock) {
        Item item = new Item();
        item.setId(id);
        item.setName("item" + id);
        item.setCategory(category);
        item.setPrice(new BigDecimal("12"));
        item.setStock(stock);
        return item;
    }

    private static Order openOrder() {
        Order order = new Order();
        order.setId(7);
        return order;
    }

    @BeforeEach
    void setUp() {
        orders = mock(OrderRepository.class);
        items = mock(ItemService.class);
        service = new OrderService();
        ReflectionTestUtils.setField(service, "orderRepository", orders);
        ReflectionTestUtils.setField(service, "itemService", items);
        ReflectionTestUtils.setField(service, "deliveryRepository", mock(DeliveryRepository.class));
        when(orders.getOrderItemsByOrderId(anyInt())).thenReturn(List.of());
    }

    private int addedQuantity() {
        ArgumentCaptor<OrderItem> line = ArgumentCaptor.forClass(OrderItem.class);
        verify(orders).addOrderItem(line.capture());
        return line.getValue().getQuantity();
    }

    @Test
    void firstAddOfADessertCupPutsTheMinimumBatch() {
        when(items.getItemById(5)).thenReturn(item(5, "dessert-cup", null));
        when(orders.getAllOrderOpen("a@b.c")).thenReturn(List.of(openOrder()));
        when(orders.getProductQuantityFromOrder(7, 5)).thenReturn(0);
        service.addToOrder("a@b.c", 5);
        assertThat(addedQuantity()).isEqualTo(10);
    }

    @Test
    void secondAddIsJustOneMore() {
        when(items.getItemById(5)).thenReturn(item(5, "dessert-cup", null));
        when(orders.getAllOrderOpen("a@b.c")).thenReturn(List.of(openOrder()));
        when(orders.getProductQuantityFromOrder(7, 5)).thenReturn(10);
        service.addToOrder("a@b.c", 5);
        verify(orders).addQuantityToOrderItem(7, 5);
        verify(orders, never()).addOrderItem(any());
    }

    @Test
    void anOrdinaryItemStillStartsAtOne() {
        when(items.getItemById(6)).thenReturn(item(6, "cookie", null));
        when(orders.getAllOrderOpen("a@b.c")).thenReturn(List.of(openOrder()));
        when(orders.getProductQuantityFromOrder(7, 6)).thenReturn(0);
        service.addToOrder("a@b.c", 6);
        assertThat(addedQuantity()).isEqualTo(1);
    }

    @Test
    void notEnoughStockForTheMinimumBatchIsRefused() {
        when(items.getItemById(5)).thenReturn(item(5, "dessert-cup", 8));
        when(orders.getAllOrderOpen("a@b.c")).thenReturn(List.of(openOrder()));
        when(orders.getProductQuantityFromOrder(7, 5)).thenReturn(0);
        try {
            service.addToOrder("a@b.c", 5);
            org.junit.jupiter.api.Assertions.fail("should be refused");
        } catch (IllegalArgumentException expected) {
            verify(orders, never()).addOrderItem(any());
        }
    }

    @Test
    void removingAtTheMinimumDropsTheWholeLine() {
        when(items.getItemById(5)).thenReturn(item(5, "dessert-cup", null));
        when(orders.getAllOrderOpen("a@b.c")).thenReturn(List.of(openOrder()));
        when(orders.getProductQuantityFromOrder(7, 5)).thenReturn(10);
        service.removeItemFromOrder("a@b.c", 5);
        verify(orders).deleteOrderItemsByOrderId(7, 5);
        verify(orders, never()).updateOrderItem(any());
    }

    @Test
    void removingAboveTheMinimumTakesOneAway() {
        when(items.getItemById(5)).thenReturn(item(5, "dessert-cup", null));
        when(orders.getAllOrderOpen("a@b.c")).thenReturn(List.of(openOrder()));
        when(orders.getProductQuantityFromOrder(7, 5)).thenReturn(11);
        service.removeItemFromOrder("a@b.c", 5);
        verify(orders).updateOrderItem(any());
        verify(orders, never()).deleteOrderItemsByOrderId(anyInt(), anyInt());
    }

    @Test
    void minimumCanBeChanged() {
        ReflectionTestUtils.setField(service, "dessertCupMin", 12);
        when(items.getItemById(5)).thenReturn(item(5, "dessert-cup", null));
        when(orders.getAllOrderOpen("a@b.c")).thenReturn(List.of(openOrder()));
        when(orders.getProductQuantityFromOrder(7, 5)).thenReturn(0);
        service.addToOrder("a@b.c", 5);
        assertThat(addedQuantity()).isEqualTo(12);
    }
}
