package model;

import java.util.List;

public abstract class Product {

    private final int id;
    private final String name;
    private final double price;
    private int stock;

    public Product(int id, String name, double price, int stock) {
        this.id = id;
        this.name = name;
        this.price = price;
        this.stock = stock;
    }

    public int getId() {
        return id;
    }

   public String getName() {
    return name ;
    }
   
    public double getPrice() {
        return price;
    }

    public synchronized int getStock() {
        return stock;
    }

    public synchronized void reduceStock(int quantity) {
        if (quantity <= 0 || quantity > stock) {
            throw new IllegalArgumentException("Not enough stock available.");
        }
        stock -= quantity;
    }

    public synchronized void increaseStock(int quantity) {
        if (quantity <= 0) {
            throw new IllegalArgumentException("Quantity must be greater than zero.");
        }
        stock += quantity;
    }

    public abstract String getCategory();

    public abstract String getDescription();
    
    public abstract List<String> getExtraFields();

    @Override
    public String toString() {
        return getDescription() + " Price: " + price + " EGP | Stock: " + getStock();
    }
}
