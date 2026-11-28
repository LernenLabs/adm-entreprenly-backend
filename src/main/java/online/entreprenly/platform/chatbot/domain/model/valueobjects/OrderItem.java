package online.entreprenly.platform.chatbot.domain.model.valueobjects;


public record OrderItem(String productName, int quantity, double unitPrice, Long productId, String productType) {
    public OrderItem(String productName, int quantity, double unitPrice) {
        this(productName, quantity, unitPrice, null, null);
    }

    
    public double subtotal() {
        return Math.round(unitPrice * quantity * 100.0) / 100.0;
    }
}
