package model;

public class CartItem {

    private final Product product;
    private int quantity;

    public CartItem(Product product, int quantity) {
        this.product = product;
        this.quantity = quantity;
    }

    public Product getProduct() {
        return product;
    }

    public int getQuantity() {
        return quantity;
    }

     public void addQuantity(int amount) {
        quantity += amount;
    }

    public void decreaseQuantity() {
        quantity--;
    }

    public double getSubtotal() {
        return product.getPrice() * quantity;
    }

    @Override
    public String toString() {
        return product.getDescription()
            + "Qty: " + quantity
            + "Unit Price: " + product.getPrice() + " EGP"
            + "Subtotal: " + getSubtotal() + " EGP";
    }
}