# 🧶 Crochet Yarn Shop

A desktop shop application for yarn and crochet tools, built with Java Swing.

## Features

- Product gallery with search by name, color, material or ID
- Add, edit and delete products, with optional product photos
- Shopping cart with stock checks and live totals
- Order confirmation that saves the order and updates the stock
- Stock rollback if saving an order fails
- Dashboard showing product count, low stock, cart units and cart total
- Data stored in plain files, so no database is needed

## Requirements

Java JDK 11 or newer.

## Run

From the project folder:

```bash
javac -encoding UTF-8 -d out -sourcepath src src/CrochetYarnShop.java
java -cp out CrochetYarnShop
```

In an IDE, mark `src` as the source folder and run `CrochetYarnShop`, with the project folder as the working directory.

## Tests

The tests are plain Java programs (no JUnit).

```bash
javac -encoding UTF-8 -d out -sourcepath src src/*Test.java
java -cp out LogicTest
java -cp out CartEdgeCasesTest
java -cp out OrderTest
java -cp out EndToEndFlowTest
```

## Project structure

```
src/
  model/     Product, Yarn, CrochetTool, CartItem
  service/   inventory, cart, orders, CSV storage, product factory
  ui/        MainFrame (Swing window)
  CrochetYarnShop.java   entry point
inventory.csv            product data
```

## Design notes

- **OOP:** `Yarn` and `CrochetTool` extend the abstract `Product` class.
- **Factory:** `ProductFactory` registers a creator for each category, so a new product type can be added without changing its `create` method.
- **Separation of layers:** model, service and UI code live in separate packages.
- **Concurrency:** order files are written on a `SwingWorker` thread, and stock operations are synchronized.

## Data files

- `inventory.csv` holds the products and stock.
- `crochet_orders.txt` is created when the first order is confirmed.
