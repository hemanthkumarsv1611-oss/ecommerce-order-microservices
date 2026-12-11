package com.hemanth.product;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.greaterThanOrEqualTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "eureka.client.enabled=false")
@AutoConfigureMockMvc
class ProductControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void listsTheSampleCatalogue() throws Exception {
        mockMvc.perform(get("/api/products"))
                .andExpect(status().isOk())
                // at least the 5 sample products (another test may have added one)
                .andExpect(jsonPath("$.length()", greaterThanOrEqualTo(5)))
                .andExpect(jsonPath("$[?(@.sku == 'PHONE-001')].name").value("5G Smartphone"));
    }

    @Test
    void findsProductBySku() throws Exception {
        mockMvc.perform(get("/api/products/LAPTOP-001"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("14-inch Laptop"))
                .andExpect(jsonPath("$.price").value(54999.00));
    }

    @Test
    void unknownSkuGives404() throws Exception {
        mockMvc.perform(get("/api/products/NOPE-999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message").value("Product not found: NOPE-999"));
    }

    @Test
    void createsProductAndRejectsDuplicateSku() throws Exception {
        String body = "{\"sku\":\"CABLE-001\",\"name\":\"USB-C Cable\",\"category\":\"Accessories\",\"price\":299}";
        mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.sku").value("CABLE-001"));
        mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidProductGives400() throws Exception {
        mockMvc.perform(post("/api/products").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sku\":\"\",\"name\":\"X\",\"price\":-5}"))
                .andExpect(status().isBadRequest());
    }
}
