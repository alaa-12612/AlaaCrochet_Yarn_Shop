package service;

import model.CartItem;
import model.Product;

import java.util.ArrayList;
import java.util.HashSet;

public class ShoppingCart {

    private final ArrayList<CartItem> items = new ArrayList<>();
    private final HashSet<Integer> productIds = new HashSet<>();   // ids of products already in the cart

    public ArrayList<CartItem> getItems() {
        return new ArrayList<>(items);
    }

    public void addProduct(Product product, int quantity) {
        if (product == null) throw new IllegalArgumentException("Please select a product.");
        if (quantity <= 0) throw new IllegalArgumentException("Quantity must be greater than zero.");
//changes
        if (productIds.contains(product.getId())) {
            CartItem existing = findItem(product.getId());
            if (existing.getQuantity() + quantity > product.getStock()) {
                throw new IllegalArgumentException("Requested quantity exceeds available stock.");
            }
            existing.addQuantity(quantity);
        } else {
            if (quantity > product.getStock()) {
                throw new IllegalArgumentException("Requested quantity exceeds available stock.");
            }
            items.add(new CartItem(product, quantity));
            productIds.add(product.getId());
        }
    }

    public void removeOne(int productId) {
        if (!productIds.contains(productId)) {
            throw new IllegalArgumentException("Product is not in the cart.");
        }
        CartItem item = findItem(productId);
        item.decreaseQuantity();
        if (item.getQuantity() <= 0) {
            items.remove(item);
            productIds.remove(productId);
        }
    }
//changes
    // Re-reads every item from the inventory (new price, new stock, deleted product).
    // Returns true if something in the cart had to change, so the UI can tell the user.
    public boolean syncWithInventory(InventoryManager inventory) {
        ArrayList<CartItem> updated = new ArrayList<>();
        boolean changed = false;

        for (CartItem item : items) {
            Product latest = inventory.getProduct(item.getProduct().getId());
            if (latest == null || latest.getStock() <= 0) {
                changed = true;
                continue;
            }
            int qty = Math.min(item.getQuantity(), latest.getStock());
            if (qty != item.getQuantity()) changed = true;
            updated.add(new CartItem(latest, qty));
        }

        items.clear();
        productIds.clear();
        for (CartItem item : updated) {
            items.add(item);
            productIds.add(item.getProduct().getId());
        }
        return changed;
    }
//
    public double calculateTotal() {
        double total = 0;
        for (CartItem item : items) total += item.getSubtotal();
        return total;
    }

    public boolean isEmpty() {
        return items.isEmpty();
    }

    public void clear() {
        items.clear();
        productIds.clear();
    }

    private CartItem findItem(int productId) {
        for (CartItem item : items) {
            if (item.getProduct().getId() == productId) return item;
        }
        throw new IllegalStateException("Cart is out of sync.");
    }
}
