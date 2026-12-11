package com.hemanth.order;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hemanth.order.client.InventoryClient;
import com.hemanth.order.client.InventoryClient.StockRequest;
import com.hemanth.order.client.ProductClient;
import com.hemanth.order.client.ProductClient.ProductDto;
import com.hemanth.order.event.OrderEvent;
import feign.FeignException;
import feign.Request;
import feign.Response;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests the order flow with the other services replaced by mocks (@MockBean), so each test can
 * decide how product and inventory behave: found, out of stock, unknown, or down.
 */
@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
class OrderApiTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private ProductClient productClient;
    @MockBean
    private InventoryClient inventoryClient;
    @MockBean
    private KafkaTemplate<String, OrderEvent> kafkaTemplate;

    @BeforeEach
    void setUp() {
        when(productClient.getProduct("LAPTOP-001"))
                .thenReturn(new ProductDto("LAPTOP-001", "14-inch Laptop", "Electronics", new BigDecimal("54999.00")));
        when(productClient.getProduct("BOOK-001"))
                .thenReturn(new ProductDto("BOOK-001", "Clean Code", "Books", new BigDecimal("599.00")));
        when(kafkaTemplate.send(anyString(), anyString(), any(OrderEvent.class)))
                .thenReturn(CompletableFuture.completedFuture(null));
    }

    /** Builds the same exception Feign throws when the other service answers with this status. */
    private static FeignException httpError(int status) {
        Request request = Request.create(Request.HttpMethod.POST, "http://service/api", Map.of(), null,
                StandardCharsets.UTF_8, null);
        Response response = Response.builder().status(status).reason("error").request(request)
                .headers(Map.of()).build();
        return FeignException.errorStatus("client#method", response);
    }

    private String order(String... skuAndQty) throws Exception {
        List<Map<String, Object>> items = new java.util.ArrayList<>();
        for (int i = 0; i < skuAndQty.length; i += 2) {
            items.add(Map.of("sku", skuAndQty[i], "quantity", Integer.parseInt(skuAndQty[i + 1])));
        }
        return objectMapper.writeValueAsString(Map.of("customerEmail", "ravi@example.com", "items", items));
    }

    private OrderEvent lastPublishedEvent() {
        ArgumentCaptor<OrderEvent> captor = ArgumentCaptor.forClass(OrderEvent.class);
        verify(kafkaTemplate).send(eq("order-events"), anyString(), captor.capture());
        return captor.getValue();
    }

    @Test
    void confirmedOrder_reservesStock_computesTotal_publishesEvent() throws Exception {
        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(order("LAPTOP-001", "1", "BOOK-001", "2")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.totalAmount").value(56197.00))
                .andExpect(jsonPath("$.lines.length()").value(2));

        verify(inventoryClient).reserve(new StockRequest("LAPTOP-001", 1));
        verify(inventoryClient).reserve(new StockRequest("BOOK-001", 2));
        verify(inventoryClient, never()).release(any());

        OrderEvent event = lastPublishedEvent();
        assertThat(event.status()).isEqualTo("CONFIRMED");
        assertThat(event.customerEmail()).isEqualTo("ravi@example.com");
    }

    @Test
    void secondItemOutOfStock_releasesFirstItem_andRejectsOrder() throws Exception {
        doThrow(httpError(409)).when(inventoryClient).reserve(new StockRequest("BOOK-001", 5));

        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(order("LAPTOP-001", "1", "BOOK-001", "5")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Not enough stock for BOOK-001"));

        // Compensation: the laptop that was already reserved is given back
        verify(inventoryClient).release(new StockRequest("LAPTOP-001", 1));
        assertThat(lastPublishedEvent().status()).isEqualTo("REJECTED");
    }

    @Test
    void unknownProduct_rejectsWithoutReservingAnything() throws Exception {
        when(productClient.getProduct("GHOST-001")).thenThrow(httpError(404));

        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(order("GHOST-001", "1")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.rejectionReason").value("Unknown product: GHOST-001"));

        verify(inventoryClient, never()).reserve(any());
    }

    @Test
    void inventoryServiceDown_gives503_andUndoesEarlierReservations() throws Exception {
        doThrow(httpError(503)).when(inventoryClient).reserve(new StockRequest("BOOK-001", 1));

        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(order("LAPTOP-001", "1", "BOOK-001", "1")))
                .andExpect(status().isServiceUnavailable());

        verify(inventoryClient).release(new StockRequest("LAPTOP-001", 1));
        verify(kafkaTemplate, never()).send(anyString(), anyString(), any(OrderEvent.class));
    }

    @Test
    void cancellingAnOrderReleasesStock_andCannotBeDoneTwice() throws Exception {
        MvcResult placed = mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content(order("BOOK-001", "3")))
                .andExpect(status().isCreated())
                .andReturn();
        long id = objectMapper.readTree(placed.getResponse().getContentAsString()).get("id").asLong();

        mockMvc.perform(post("/api/orders/" + id + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        verify(inventoryClient).release(new StockRequest("BOOK-001", 3));

        mockMvc.perform(post("/api/orders/" + id + "/cancel")).andExpect(status().isConflict());
        verify(kafkaTemplate, times(2)).send(eq("order-events"), anyString(), any(OrderEvent.class));
    }

    @Test
    void orderLookupAndValidation() throws Exception {
        mockMvc.perform(get("/api/orders/999999")).andExpect(status().isNotFound());

        mockMvc.perform(post("/api/orders").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerEmail\":\"not-an-email\",\"items\":[]}"))
                .andExpect(status().isBadRequest());
    }
}
