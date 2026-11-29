package online.entreprenly.platform;

import org.junit.jupiter.api.Test;
import online.entreprenly.platform.chatbot.application.internal.outboundservices.acl.SubscriptionAccessChecker;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.mockito.Mockito.when;
import static org.junit.jupiter.api.Assertions.assertEquals;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
    "spring.profiles.active=av2",
    "spring.datasource.url=jdbc:h2:mem:customer_orders;MODE=PostgreSQL;DB_CLOSE_DELAY=-1",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@AutoConfigureMockMvc
class StorefrontOrdersTest {
    static final String SIGNUP = "/api/v1/authentication/customer-sign-up";
    static final String ORDERS = "/api/v1/customer-orders";
    static final String PASSWORD = "ValidCustomerPassword1!";

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate database;
    @MockitoBean SubscriptionAccessChecker subscriptions;

    @Test
    void validatesTermsAndKeepsCustomersOutOfMerchantEndpoints() throws Exception {
        mvc.perform(post(SIGNUP).contentType("application/json")
                .content(credentials("no-terms@example.com")))
                .andExpect(status().isBadRequest());
        var incomplete = credentials("incomplete-contact@example.com")
                .replace("}", ",\"termsVersion\":\"1\",\"name\":\"Ana\"}");
        mvc.perform(post(SIGNUP).contentType("application/json").content(incomplete))
                .andExpect(status().isBadRequest());
        var buyer = customer("role-check@example.com");
        mvc.perform(get("/api/v1/chat-orders").header("Authorization", buyer))
                .andExpect(status().isForbidden());
        mvc.perform(get(ORDERS)).andExpect(status().isUnauthorized());
    }

    @Test
    void submitsMultipleProductsOnceAndShowsStatusOnlyToTheBuyer() throws Exception {
        var owner = merchant("test.beta@entreprenly.online");
        var anotherMerchant = merchant("another-merchant@example.com");
        var first = customer("first-buyer@example.com", ",\"name\":\"Ana María\",\"lastName\":\"López Ruiz\",\"phone\":\"+51912345678\"");
        var other = customer("other-buyer@example.com");
        var catalog = json.readTree(mvc.perform(get("/api/v1/public-catalog"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        var one = catalog.valueStream().filter(p -> p.path("stock").asDouble() >= 2
                && p.path("productType").asString().equals("unit")).findFirst().orElseThrow();
        var two = catalog.valueStream().filter(p -> p.path("stock").asDouble() >= 2
                && p.path("productType").asString().equals("weight")).findFirst().orElseThrow();
        var line1 = """
                {"id":%d,"productType":"%s","quantity":1}
                """.formatted(one.path("id").asLong(), one.path("productType").asString()).strip();
        var line2 = """
                {"id":%d,"productType":"%s","quantity":1}
                """.formatted(two.path("id").asLong(), two.path("productType").asString()).strip();
        var order = """
                {"requestId":"25d9c192-e037-492f-938a-6d0b641bac20","items":[%s,%s]}
                """.formatted(line1, line2);
        var invalidOrder = order.replace(line2, line1.replace("\"quantity\":1", "\"quantity\":1000000"));
        mvc.perform(post(ORDERS).header("Authorization", first).contentType("application/json").content(invalidOrder))
                .andExpect(status().isConflict());
        var created = json.readTree(mvc.perform(post(ORDERS).header("Authorization", first)
                .contentType("application/json").content(order))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.customerPhone").doesNotExist())
                .andReturn().getResponse().getContentAsString());
        mvc.perform(post(ORDERS).header("Authorization", first).contentType("application/json").content(order))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.id").value(created.path("id").asLong()));
        mvc.perform(get(ORDERS).header("Authorization", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mvc.perform(get(ORDERS).header("Authorization", first))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].status").value("PENDING"));

        var orderPath = "/api/v1/chat-orders/" + created.path("id").asLong();
        mvc.perform(get(orderPath).header("Authorization", owner)).andExpect(status().isOk())
                .andExpect(jsonPath("$.customerName").value("Ana María López Ruiz"))
                .andExpect(jsonPath("$.customerPhone").value("+51912345678"));
        mvc.perform(get("/api/v1/chat-orders").header("Authorization", owner))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].customerName").value("Ana María López Ruiz"));
        var confirm = """
                {"status":"CONFIRMED","hasReceipt":false}
                """;
        mvc.perform(get(orderPath).header("Authorization", anotherMerchant)).andExpect(status().isNotFound());
        mvc.perform(get(orderPath).header("Authorization", other)).andExpect(status().isForbidden());
        mvc.perform(put(orderPath).header("Authorization", anotherMerchant)
                .contentType("application/json").content(confirm)).andExpect(status().isNotFound());
        mvc.perform(put(orderPath).header("Authorization", owner).contentType("application/json").content(confirm))
                .andExpect(status().isBadRequest());
        var payment = """
                {"status":"CONFIRMED","hasReceipt":false,"paymentMethod":"CASH"}
                """;
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(put(orderPath).header("Authorization", owner).contentType("application/json").content(payment))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.paymentMethod").value("CASH"))
                    .andExpect(jsonPath("$.hasReceipt").value(false));
        }
        var remaining = publicCatalog();
        for (var original : List.of(one, two)) {
            assertEquals(original.path("stock").asDouble() - 1, stockFor(remaining, original), 0.001);
        }
        mvc.perform(get("/api/v1/sales").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].paymentMethod").value("CASH"))
                .andExpect(jsonPath("$[0].status").value("COMPLETED"))
                .andExpect(jsonPath("$[0].items.length()").value(2))
                .andExpect(jsonPath("$[0].total").value(created.path("total").asDouble()));
        mvc.perform(get(ORDERS).header("Authorization", first))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].status").value("CONFIRMED"));
        mvc.perform(put(orderPath).header("Authorization", owner).contentType("application/json")
                .content(confirm.replace("CONFIRMED", "CANCELLED"))).andExpect(status().isConflict());
        var legacyOrder = json.readTree(mvc.perform(post(ORDERS).header("Authorization", first)
                .contentType("application/json").content(order.replace("25d9c192-e037-492f-938a-6d0b641bac20",
                        "25d9c192-e037-492f-938a-6d0b641bac21")))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        long legacyId = legacyOrder.path("id").asLong();
        String legacyPath = "/api/v1/chat-orders/" + legacyId;
        database.update("update chat_orders set status = 'CONFIRMED' where id = ?", legacyId);
        database.update("update inventory_weight_lots set quantity_kg = 0 where product_id = ? and owner_email = ?",
                two.path("id").asLong(), "test.beta@entreprenly.online");
        mvc.perform(put(legacyPath).header("Authorization", owner).contentType("application/json").content(payment))
                .andExpect(status().isConflict());
        assertEquals(stockFor(remaining, one), stockFor(publicCatalog(), one), 0.001);
        mvc.perform(get("/api/v1/sales").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(get(legacyPath).header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paymentMethod").doesNotExist());

        database.update("""
                update inventory_weight_lots set quantity_kg = 1 where id = (
                    select min(id) from inventory_weight_lots where product_id = ? and owner_email = ?
                )
                """, two.path("id").asLong(), "test.beta@entreprenly.online");
        mvc.perform(put(legacyPath).header("Authorization", owner).contentType("application/json").content(payment))
                .andExpect(status().isOk()).andExpect(jsonPath("$.paymentMethod").value("CASH"));
        mvc.perform(get("/api/v1/sales").header("Authorization", owner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
    }

    @Test
    void customerUpdatesOwnNameAndChangesPasswordUsingExistingSecurityFlow() throws Exception {
        var buyer = customer("customer-profile@example.com");
        var other = customer("unchanged-profile@example.com");
        var merchantSession = merchant("merchant-profile@example.com");
        var account = "/api/v1/customers/me";
        mvc.perform(get(account).header("Authorization", merchantSession)).andExpect(status().isForbidden());
        mvc.perform(get(account).header("Authorization", buyer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(""));
        mvc.perform(put(account).header("Authorization", buyer).contentType("application/json")
                .content("{\"name\":\"  Ana López  \",\"email\":\"unchanged-profile@example.com\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value("Ana López"))
                .andExpect(jsonPath("$.email").value("customer-profile@example.com"));
        mvc.perform(put(account).header("Authorization", buyer).contentType("application/json")
                .content("""
                        {"name":"Ana", "lastName":"López Ruiz", "phone":"+51 912 345 678"}
                        """))
                .andExpect(status().isOk()).andExpect(jsonPath("$.lastName").value("López Ruiz"))
                .andExpect(jsonPath("$.phone").value("+51912345678"));
        mvc.perform(get(account).header("Authorization", other))
                .andExpect(status().isOk()).andExpect(jsonPath("$.name").value(""));
        String newPassword = "NewCustomerPassword123!";
        mvc.perform(put("/api/v1/users/me/password").header("Authorization", buyer).contentType("application/json")
                .content("{\"currentPassword\":\"" + PASSWORD + "\",\"newPassword\":\"" + newPassword + "\"}"))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/authentication/customer-sign-in").contentType("application/json")
                .content(credentials("customer-profile@example.com"))).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/v1/authentication/customer-sign-in").contentType("application/json")
                .content(credentials("customer-profile@example.com").replace(PASSWORD, newPassword)))
                .andExpect(status().isOk());
    }

    private JsonNode publicCatalog() throws Exception {
        return json.readTree(mvc.perform(get("/api/v1/public-catalog")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString());
    }

    private double stockFor(JsonNode catalog, JsonNode product) {
        return catalog.valueStream()
                .filter(p -> p.path("id").equals(product.path("id"))
                        && p.path("productType").equals(product.path("productType")))
                .findFirst().orElseThrow().path("stock").asDouble();
    }

    private String merchant(String email) throws Exception {
        when(subscriptions.canUseChatbot(email)).thenReturn(true);
        mvc.perform(post("/api/v1/authentication/sign-up").contentType("application/json").content(credentials(email)))
                .andExpect(status().isCreated());
        var session = mvc.perform(post("/api/v1/authentication/sign-in")
                .contentType("application/json").content(credentials(email)))
                .andExpect(status().isOk()).andReturn().getResponse();
        return "Bearer " + json.readTree(session.getContentAsString()).path("token").asString();
    }

    private static String credentials(String email) {
        return """
                {"email":"%s","password":"%s"}
                """.formatted(email, PASSWORD).strip();
    }

    private String customer(String email) throws Exception {
        return customer(email, "");
    }

    private String customer(String email, String profileFields) throws Exception {
        var body = credentials(email);
        mvc.perform(post(SIGNUP).contentType("application/json")
                .content(body.substring(0, body.length() - 1) + ",\"termsVersion\":\"1\"" + profileFields + "}"))
                .andExpect(status().isCreated());
        var response = mvc.perform(post("/api/v1/authentication/customer-sign-in")
                .contentType("application/json").content(body))
                .andExpect(status().isOk()).andReturn().getResponse();
        return "Bearer " + json.readTree(response.getContentAsString()).path("token").asString();
    }
}
