package com.hemanth.inventory;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
class InventoryApiTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private StockRepository repository;

    private void send(String path, String sku, int quantity, int expectedStatus) throws Exception {
        mockMvc.perform(post("/api/inventory/" + path).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"" + sku + "\",\"quantity\":" + quantity + "}"))
                .andExpect(status().is(expectedStatus));
    }

    @Test
    void reserveThenReleaseUpdatesStock() throws Exception {
        repository.save(new StockItem("API-TEST-1", 5));

        send("reserve", "API-TEST-1", 3, 200);
        mockMvc.perform(get("/api/inventory/API-TEST-1")).andExpect(jsonPath("$.available").value(2));

        send("release", "API-TEST-1", 3, 200);
        mockMvc.perform(get("/api/inventory/API-TEST-1")).andExpect(jsonPath("$.available").value(5));
    }

    @Test
    void reservingMoreThanAvailableGives409AndChangesNothing() throws Exception {
        repository.save(new StockItem("API-TEST-2", 2));

        send("reserve", "API-TEST-2", 3, 409);
        mockMvc.perform(get("/api/inventory/API-TEST-2")).andExpect(jsonPath("$.available").value(2));
    }

    @Test
    void unknownSkuGives404() throws Exception {
        send("reserve", "UNKNOWN-SKU", 1, 404);
    }

    @Test
    void zeroQuantityGives400() throws Exception {
        send("reserve", "API-TEST-1", 0, 400);
    }
}
