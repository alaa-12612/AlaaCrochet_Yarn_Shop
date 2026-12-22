package service;

import model.CartItem;
import model.Product;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;

public class InventoryManager {

    //State & Thread Safety
    private final HashMap<Integer, Product> products = new HashMap<>();
    private final CsvInventoryStorage storage;

    public InventoryManager(CsvInventoryStorage storage) {
        this.storage = storage;
    }

    //CRUD, validate, checkDuplicate
    public synchronized int getNextProductId() {
        return products.keySet().stream().mapToInt(Integer::intValue).max().orElse(0) + 1;
    }

    public synchronized void addProduct(Product product) {
        validate(product);
        if (products.containsKey(product.getId())) {
            throw new IllegalArgumentException("A product with this ID already exists.");
        }
        checkDuplicate(product);
        products.put(product.getId(), product);
        saveOrUndo(product.getId(), null);
    }

    public synchronized void updateProduct(Product product) {
        validate(product);
        Product old = products.get(product.getId());
        if (old == null) throw new IllegalArgumentException("Product does not exist.");
        checkDuplicate(product);
        products.put(product.getId(), product);
        saveOrUndo(product.getId(), old);
    }

    public synchronized void deleteProduct(int productId) {
        Product removed = products.remove(productId);
        if (removed == null) throw new IllegalArgumentException("Product does not exist.");
        saveOrUndo(productId, removed);
    }

    private void saveOrUndo(int id, Product oldValue) {
        try {
            saveInventory();
        } catch (RuntimeException e) {
            if (oldValue == null) products.remove(id);
            else products.put(id, oldValue);
            throw e;
        }
    }

    private void validate(Product product) {
        if (product == null) throw new IllegalArgumentException("Product cannot be null.");
        if (!(product.getPrice() > 0) || Double.isInfinite(product.getPrice())) {
            throw new IllegalArgumentException("Price must be a valid number greater than zero.");
        }
        if (product.getStock() < 0) throw new IllegalArgumentException("Stock cannot be negative.");
    }

    private void checkDuplicate(Product product) {
        for (Product other : products.values()) {
            if (other.getId() != product.getId()
                && other.getDescription().equalsIgnoreCase(product.getDescription())) {
                throw new IllegalArgumentException("This product already exists (ID " + other.getId() + ").");
            }
        }
    }

    public synchronized Product getProduct(int id) {
        return products.get(id);
    }


    //asta3lam 3n products , confirm and rollback purchase
    public synchronized ArrayList<Product> getAllProducts() {
        ArrayList<Product> list = new ArrayList<>(products.values());
        list.sort(Comparator.comparingInt(Product::getId));
        return list;
    }

  public synchronized void confirmPurchase(List<CartItem> items) {
    for (CartItem item : items) {
        Product p = products.get(item.getProduct().getId());
        if (p == null) throw new IllegalStateException("Product no longer exists.");
        if (p.getStock() < item.getQuantity()) {
            throw new IllegalStateException("Not enough stock for: " + p.getDescription());
        }
    }
    for (CartItem item : items) {
        products.get(item.getProduct().getId()).reduceStock(item.getQuantity());
    }
}

public synchronized void rollbackPurchase(List<CartItem> items) {
    for (CartItem item : items) {
        Product p = products.get(item.getProduct().getId());
        if (p != null) p.increaseStock(item.getQuantity());
    }
}


    //save and load inventory
    public synchronized void saveInventory() {
        try {
            storage.save(products.values());
        } catch (IOException e) {
            throw new UncheckedIOException("Could not save inventory.csv: " + e.getMessage(), e);
        }
    }

    public synchronized void loadInventory() {
        try {
            List<Product> loaded = storage.load();
            HashMap<Integer, Product> temp = new HashMap<>();
            for (Product p : loaded) {
                validate(p);
                if (temp.put(p.getId(), p) != null) {
                    throw new IllegalStateException("Duplicate product ID " + p.getId() + " in inventory.csv");
                }
            }
            products.clear();
            products.putAll(temp);
        } catch (IOException e) {
            throw new UncheckedIOException(e.getMessage(), e);
        }
    }
}