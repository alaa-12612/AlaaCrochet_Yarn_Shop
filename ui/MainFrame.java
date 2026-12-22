package ui;

import model.CartItem;
import model.Product;
import service.InventoryManager;
import service.OrderManager;
import service.ProductFactory;
import service.ShoppingCart;

import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Arc2D;
import java.awt.geom.CubicCurve2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Dashboard-style main window.
 *
 * Only the LOOK of the window lives in the "ui layout" section (top of the file).
 * Everything from the "products" section down is the original logic and event handling.
 */
public class MainFrame extends JFrame {

    private static final String[] YARN_MATERIALS = {"Cotton", "Acrylic", "Velvet", "Wool"};

    // ---- palette
    private static final Color BG      = new Color(0xFBF6F1);
    private static final Color PANEL   = Color.WHITE;
    private static final Color ACCENT  = new Color(0xB5476B);
    private static final Color DARK    = new Color(0x3B2A33);
    private static final Color MUTED   = new Color(0x8A7A80);
    private static final Color LINE    = new Color(0xEADFD8);
    private static final Color GOOD    = new Color(0x2E8B57);
    private static final Color WARN    = new Color(0xD9822B);
    private static final Color BAD     = new Color(0xC0392B);

    private final InventoryManager inventory;
    private final ProductFactory productFactory;
    private final ShoppingCart cart;
    private final OrderManager orderManager;

    private JComboBox<Product> productCombo;
    private JTextField quantityField, totalField;
    private DefaultListModel<CartItem> cartModel;
    private JList<CartItem> cartList;
    private JTextArea previewArea;
    private JLabel statusLabel;
    private JButton newProductButton, editProductButton, deleteProductButton;
    private JButton addButton, removeButton, confirmButton, clearButton;

    // dashboard-only widgets
    private JPanel galleryGrid;
    private JTextField searchField;
    private JLabel searchCountLabel;
    private List<Product> lastProducts = new ArrayList<>();   // full list; the search only filters what is shown
    private final Map<Integer, JPanel> cardMap = new HashMap<>();
    private final Map<String, ImageIcon> imageCache = new HashMap<>();
    private JLabel productsStat, lowStockStat, cartUnitsStat, cartTotalStat;

    public MainFrame(InventoryManager inventory, ProductFactory productFactory) {
        this.inventory = inventory;
        this.productFactory = productFactory;
        this.cart = new ShoppingCart();
        this.orderManager = new OrderManager();

        setTitle("Crochet Yarn Shop");
        setSize(1280, 780);
        setMinimumSize(new Dimension(1100, 680));
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLocationRelativeTo(null);
        BackgroundPanel background = new BackgroundPanel();
        background.setLayout(new BorderLayout());
        setContentPane(background);

        createGUI();
        refreshProducts();
        refreshCart();
    }

    // ================================================================ image resolution helpers

    private File resolveImageFile(String fileName) {
        String[] candidates = {
            "ui/images/" + fileName,
            "src/ui/images/" + fileName,
            "src/main/resources/images/" + fileName,
            "src/main/resources/ui/images/" + fileName,
            "resources/images/" + fileName,
            "images/" + fileName,
            "../images/" + fileName
        };
        for (String path : candidates) {
            File f = new File(path);
            if (f.isFile()) return f;
        }
        return null;
    }

    private BufferedImage readImageAnyWay(String fileName) {
        File file = resolveImageFile(fileName);
        if (file != null) {
            try {
                BufferedImage img = ImageIO.read(file);
                if (img != null) return img;
            } catch (Exception ignored) {
            }
        }
        for (String resource : new String[]{"images/" + fileName, "/images/" + fileName, "/ui/images/" + fileName}) {
            try (InputStream is = MainFrame.class.getResourceAsStream(resource)) {
                if (is != null) {
                    BufferedImage img = ImageIO.read(is);
                    if (img != null) return img;
                }
            } catch (Exception ignored) {
            }
        }
        return null;
    }

    private void saveProductImage(int productId, File sourceFile) {
        try {
            File targetDir = new File("ui/images");
            if (!targetDir.exists()) {
                targetDir = new File("src/ui/images");
            }
            if (!targetDir.exists()) {
                targetDir = new File("images");
            }
            if (!targetDir.exists()) {
                targetDir.mkdirs();
            }

            // Remove old images with different extensions for the same product ID
            for (String oldExt : new String[]{".png", ".jpg", ".jpeg"}) {
                File oldFile = new File(targetDir, productId + oldExt);
                if (oldFile.exists()) {
                    oldFile.delete();
                }
            }

            String name = sourceFile.getName().toLowerCase();
            String ext = name.endsWith(".jpg") ? ".jpg" : (name.endsWith(".jpeg") ? ".jpeg" : ".png");
            File dest = new File(targetDir, productId + ext);

            Files.copy(
                sourceFile.toPath(),
                dest.toPath(),
                StandardCopyOption.REPLACE_EXISTING
            );

            imageCache.clear();
        } catch (Exception ex) {
            throw new RuntimeException("Failed to save product image: " + ex.getMessage(), ex);
        }
    }

    // ================================================================ background photo

    /*
     * BackgroundPanel
     */
    private class BackgroundPanel extends JPanel {
        // Already shrunk AND tinted once, so painting it later is just a cheap scaled copy.
        private final BufferedImage sourceImage;
        private BufferedImage cachedScaled;
        private int lastW = -1;
        private int lastH = -1;
        private final Timer debounceTimer;

        BackgroundPanel() {
            BufferedImage raw = null;
            for (String ext : new String[]{".png", ".jpg", ".jpeg"}) {
                raw = readImageAnyWay("background" + ext);
                if (raw != null) break;
            }
            if (raw == null) {
                System.err.println("[MainFrame] background image not found (looked for images/background.png|jpg|jpeg).");
                System.err.println("[MainFrame] Working directory: " + new File(".").getAbsolutePath());
            }
            sourceImage = (raw != null) ? prepare(raw, 1280) : null;
            setOpaque(true);
            setBackground(BG);

            // While the window is being resized we paint the fast way; once it stops we build one sharp copy.
            debounceTimer = new Timer(150, e -> {
                cachedScaled = buildScaledImage(getWidth(), getHeight());
                lastW = getWidth();
                lastH = getHeight();
                repaint();
            });
            debounceTimer.setRepeats(false);
        }

        /** Shrinks the picture (max 1280 px) and bakes the light overlay into it, once. */
        private BufferedImage prepare(BufferedImage img, int maxDim) {
            double s = Math.min(1.0, Math.min((double) maxDim / img.getWidth(), (double) maxDim / img.getHeight()));
            int nw = Math.max(1, (int) Math.round(img.getWidth() * s));
            int nh = Math.max(1, (int) Math.round(img.getHeight() * s));
            BufferedImage out = new BufferedImage(nw, nh, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = out.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.setColor(Color.WHITE);
            g2.fillRect(0, 0, nw, nh);
            g2.drawImage(img, 0, 0, nw, nh, null);
            g2.setColor(new Color(255, 250, 247, 150));   // light overlay so the text stays readable
            g2.fillRect(0, 0, nw, nh);
            g2.dispose();
            return out;
        }

        private BufferedImage buildScaledImage(int targetW, int targetH) {
            if (sourceImage == null || targetW <= 0 || targetH <= 0) return null;
            int iw = sourceImage.getWidth();
            int ih = sourceImage.getHeight();
            double scale = Math.max((double) targetW / iw, (double) targetH / ih);
            int w = (int) Math.ceil(iw * scale);
            int h = (int) Math.ceil(ih * scale);

            BufferedImage out = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_RGB);
            Graphics2D g2 = out.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g2.drawImage(sourceImage, (targetW - w) / 2, (targetH - h) / 2, w, h, null);
            g2.dispose();
            return out;
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (sourceImage == null) return;

            int w = getWidth();
            int h = getHeight();
            if (w <= 0 || h <= 0) return;

            // Normal case: the ready-made copy for this exact size is just one fast blit.
            if (cachedScaled != null && lastW == w && lastH == h) {
                g.drawImage(cachedScaled, 0, 0, null);
                return;
            }

            // Fast path while resizing: no overlay, no smoothing, so dragging stays smooth.
            Graphics2D g2 = (Graphics2D) g.create();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_NEAREST_NEIGHBOR);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_SPEED);
            int iw = sourceImage.getWidth();
            int ih = sourceImage.getHeight();
            double scale = Math.max((double) w / iw, (double) h / ih);
            int sw = (int) Math.ceil(iw * scale);
            int sh = (int) Math.ceil(ih * scale);
            g2.drawImage(sourceImage, (w - sw) / 2, (h - sh) / 2, sw, sh, null);
            g2.dispose();

            debounceTimer.restart();
        }
    }

    //================================================================ logo photo
    /*
     *logo
     */
   private ImageIcon loadUiPhoto(String fileName, int width, int height) {
        BufferedImage image = readImageAnyWay(fileName);
        if (image != null) {
            double scale = Math.min((double) width / image.getWidth(), (double) height / image.getHeight());
            int w = Math.max(1, (int) Math.round(image.getWidth() * scale));
            int h = Math.max(1, (int) Math.round(image.getHeight() * scale));

            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = out.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g2.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.drawImage(image, 0, 0, w, h, null);
            g2.dispose();
            return new ImageIcon(out);
        }
        return new ImageIcon(paintYarn(width, height, new Color(0xFFE3D6), false));
    }

    // ================================================================ ui layout

    private void createGUI() {
        add(createHeader(), BorderLayout.NORTH);

        JPanel body = new JPanel(new BorderLayout(18, 14));
        body.setOpaque(false);
        body.setBorder(BorderFactory.createEmptyBorder(16, 20, 8, 20));
        body.add(createStatsRow(), BorderLayout.NORTH);
        body.add(createGalleryPanel(), BorderLayout.CENTER);
        body.add(createOrderPanel(), BorderLayout.EAST);
        add(body, BorderLayout.CENTER);

        add(createBottomPanel(), BorderLayout.SOUTH);
    }

    private JPanel createHeader() {
        JPanel header = new JPanel(new BorderLayout(14, 0));
        header.setOpaque(false);
        header.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createMatteBorder(0, 0, 1, 0, LINE),
            BorderFactory.createEmptyBorder(12, 22, 12, 22)
        ));

        JLabel logo = new JLabel(loadUiPhoto("logo.png", 56, 56));
        header.add(logo, BorderLayout.WEST);

        JLabel title = new JLabel("A'laa Crochet_Yarn_shop 💛");
      title.setFont(new Font("Serif", Font.BOLD | Font.ITALIC, 30));
        title.setForeground(DARK);

        JPanel text = new JPanel(new GridLayout(1, 1));
        text.setOpaque(false);
        text.add(title);
        header.add(text, BorderLayout.CENTER);
        return header;
    }
    
    private JPanel createStatsRow() {
        productsStat = new JLabel("0");
        lowStockStat = new JLabel("0");
        cartUnitsStat = new JLabel("0");
        cartTotalStat = new JLabel("0.00 EGP");

        JPanel row = new JPanel(new GridLayout(1, 4, 14, 0));
        row.setOpaque(false);
        row.add(statCard("Products", productsStat, ACCENT));
        row.add(statCard("Low stock (5 or less)", lowStockStat, WARN));
        row.add(statCard("Units in cart", cartUnitsStat, new Color(0x4F7CAC)));
        row.add(statCard("Cart total", cartTotalStat, GOOD));
        return row;
    }

    private JPanel statCard(String caption, JLabel value, Color accent) {
        value.setFont(new Font("SansSerif", Font.BOLD, 24));
        value.setForeground(DARK);
        JLabel cap = new JLabel(caption);
        cap.setFont(new Font("SansSerif", Font.PLAIN, 12));
        cap.setForeground(MUTED);

        JPanel inner = new JPanel(new GridLayout(2, 1, 0, 2));
        inner.setOpaque(false);
        inner.add(cap);
        inner.add(value);

        JPanel bar = new JPanel();
        bar.setBackground(accent);
        bar.setPreferredSize(new Dimension(5, 10));

        JPanel card = new JPanel(new BorderLayout(12, 0));
        card.setBackground(PANEL);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(LINE, 1, true),
            BorderFactory.createEmptyBorder(10, 10, 10, 14)));
        card.add(bar, BorderLayout.WEST);
        card.add(inner, BorderLayout.CENTER);
        return card;
    }

    // ---- product gallery (left / center)

    private JPanel createGalleryPanel() {
        JLabel heading = new JLabel("Our Collection");
        heading.setFont(new Font("Serif", Font.BOLD, 18));
        heading.setForeground(DARK);

        productCombo = new JComboBox<>();
        productCombo.setPreferredSize(new Dimension(330, 30));
        productCombo.addActionListener(e -> updateGallerySelection());
        newProductButton = button("Add Product", ACCENT, Color.WHITE);
        editProductButton = button("Edit", new Color(0x4F7CAC), Color.WHITE);
        deleteProductButton = button("Delete", BAD, Color.WHITE);

        newProductButton.addActionListener(e -> showProductDialog(null));
        editProductButton.addActionListener(e -> editSelectedProduct());
        deleteProductButton.addActionListener(e -> deleteSelectedProduct());

        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        tools.setOpaque(false);
        tools.add(new JLabel("Selected:"));
        tools.add(productCombo);
        tools.add(newProductButton);
        tools.add(editProductButton);
        tools.add(deleteProductButton);

        JPanel top = new JPanel(new BorderLayout());
        top.setOpaque(false);
        top.add(heading, BorderLayout.WEST);
        top.add(tools, BorderLayout.EAST);

        // ---- search row (filters the cards below; does not touch the inventory)
        searchField = new JTextField(26) {
            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (getText().isEmpty()) {
                    Graphics2D g2 = (Graphics2D) g.create();
                    g2.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
                    g2.setColor(MUTED);
                    g2.setFont(getFont().deriveFont(Font.ITALIC));
                    Insets in = getInsets();
                    FontMetrics fm = g2.getFontMetrics();
                    g2.drawString("Search by name, color, material or ID...", in.left,
                        (getHeight() + fm.getAscent() - fm.getDescent()) / 2);
                    g2.dispose();
                }
            }
        };
        searchField.setFont(new Font("SansSerif", Font.PLAIN, 13));
        searchField.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(LINE, 1, true),
            BorderFactory.createEmptyBorder(6, 10, 6, 10)));
        searchField.getDocument().addDocumentListener(new DocumentListener() {
            @Override public void insertUpdate(DocumentEvent e) { applySearch(); }
            @Override public void removeUpdate(DocumentEvent e) { applySearch(); }
            @Override public void changedUpdate(DocumentEvent e) { applySearch(); }
        });
        // Enter = select the first product that matches
        searchField.addActionListener(e -> {
            for (Product p : lastProducts) {
                if (matchesSearch(p, searchText())) {
                    productCombo.setSelectedItem(p);
                    break;
                }
            }
        });
        // Escape = clear
        searchField.getInputMap(JComponent.WHEN_FOCUSED).put(KeyStroke.getKeyStroke("ESCAPE"), "clearSearch");
        searchField.getActionMap().put("clearSearch", new AbstractAction() {
            @Override public void actionPerformed(java.awt.event.ActionEvent e) { searchField.setText(""); }
        });

        JButton clearSearchButton = button("Clear", new Color(0x8A7A80), Color.WHITE);
        clearSearchButton.addActionListener(e -> {
            searchField.setText("");
            searchField.requestFocusInWindow();
        });

        searchCountLabel = new JLabel(" ");
        searchCountLabel.setFont(new Font("SansSerif", Font.PLAIN, 12));
        searchCountLabel.setForeground(DARK);

        JPanel searchRow = new JPanel(new BorderLayout(8, 0));
        searchRow.setOpaque(false);
        searchRow.add(searchField, BorderLayout.CENTER);
        JPanel searchRight = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        searchRight.setOpaque(false);
        searchRight.add(clearSearchButton);
        searchRight.add(searchCountLabel);
        searchRow.add(searchRight, BorderLayout.EAST);

        JPanel header = new JPanel(new BorderLayout(0, 8));
        header.setOpaque(false);
        header.add(top, BorderLayout.NORTH);
        header.add(searchRow, BorderLayout.CENTER);

        galleryGrid = new JPanel(new GridLayout(0, 3, 18, 18));
        galleryGrid.setOpaque(false);
        JPanel holder = new JPanel(new BorderLayout());
        holder.setOpaque(false);
        holder.add(galleryGrid, BorderLayout.NORTH);

        JScrollPane scroll = new JScrollPane(holder);
        scroll.setBorder(BorderFactory.createEmptyBorder());
        scroll.setOpaque(false);
        scroll.getViewport().setOpaque(false);
        scroll.getVerticalScrollBar().setUnitIncrement(18);
        scroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);

        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setOpaque(false);
        panel.add(header, BorderLayout.NORTH);
        panel.add(scroll, BorderLayout.CENTER);
        return panel;
    }

    private void rebuildGallery(List<Product> all) {
        if (all != lastProducts) lastProducts = new ArrayList<>(all);
        String q = searchText();

        galleryGrid.removeAll();
        cardMap.clear();
        int shown = 0;
        for (Product p : lastProducts) {
            if (!matchesSearch(p, q)) continue;
            JPanel card = createProductCard(p);
            cardMap.put(p.getId(), card);
            galleryGrid.add(card);
            shown++;
        }
        if (lastProducts.isEmpty()) {
            JLabel empty = new JLabel("No products yet - click \"Add Product\" to start.", SwingConstants.CENTER);
            empty.setForeground(DARK);
            galleryGrid.add(empty);
        } else if (shown == 0) {
            JLabel none = new JLabel("No products match \"" + searchField.getText().trim() + "\".", SwingConstants.CENTER);
            none.setForeground(DARK);
            galleryGrid.add(none);
        }
        searchCountLabel.setText(q.isEmpty() ? lastProducts.size() + " products"
                                             : shown + " of " + lastProducts.size());
        galleryGrid.revalidate();
        galleryGrid.repaint();
        updateGallerySelection();
    }

    // ---- search (UI only: it just hides cards, the inventory is never changed)

    private String searchText() {
        return searchField == null ? "" : searchField.getText().trim().toLowerCase();
    }

    private void applySearch() {
        rebuildGallery(lastProducts);
    }

    /** Every word typed must appear somewhere in the product's id, name, category, material or color. */
    private boolean matchesSearch(Product p, String q) {
        if (q == null || q.isEmpty()) return true;
        StringBuilder sb = new StringBuilder();
        sb.append(p.getId()).append(' ').append(p.getName()).append(' ')
          .append(p.getDescription()).append(' ').append(p.getCategory());
        List<String> extra = p.getExtraFields();
        if (extra != null) for (String e : extra) sb.append(' ').append(e);
        String haystack = sb.toString().toLowerCase();
        for (String word : q.split("\\s+")) {
            if (!haystack.contains(word)) return false;
        }
        return true;
    }

    private JPanel createProductCard(Product p) {
        JComponent photo = new PhotoPanel(photoFor(p, 400, 240).getImage());
        photo.setBorder(BorderFactory.createEmptyBorder(8, 8, 0, 8));

        boolean isYarn = "Yarn".equalsIgnoreCase(p.getCategory());
        String colorName = "";
        if (isYarn && p.getExtraFields() != null && p.getExtraFields().size() > 1) {
            colorName = p.getExtraFields().get(1);
        }

        JLabel category = new JLabel(p.getCategory().toUpperCase() + (colorName.isEmpty() ? "" : " • " + colorName));
        category.setFont(new Font("SansSerif", Font.BOLD, 11));
        category.setForeground(isYarn ? ACCENT : new Color(0x4F7CAC));

        JLabel name = new JLabel(p.getDescription());
        name.setFont(new Font("SansSerif", Font.BOLD, 15));
        name.setForeground(DARK);

        JLabel price = new JLabel(String.format("%.2f EGP", p.getPrice()));
        price.setFont(new Font("SansSerif", Font.BOLD, 16));
        price.setForeground(ACCENT);

        int stock = p.getStock();
        JLabel stockLabel = new JLabel(stock <= 0 ? "Out of stock" : "In stock: " + stock);
        stockLabel.setFont(new Font("SansSerif", Font.BOLD, 12));
        stockLabel.setForeground(stock <= 0 ? BAD : (stock <= 5 ? WARN : GOOD));

        JPanel priceRow = new JPanel(new BorderLayout());
        priceRow.setOpaque(false);
        priceRow.add(price, BorderLayout.WEST);
        priceRow.add(stockLabel, BorderLayout.EAST);

        JPanel info = new JPanel();
        info.setLayout(new BoxLayout(info, BoxLayout.Y_AXIS));
        info.setOpaque(false);
        info.setBorder(BorderFactory.createEmptyBorder(10, 12, 12, 12));

        category.setAlignmentX(Component.LEFT_ALIGNMENT);
        name.setAlignmentX(Component.LEFT_ALIGNMENT);
        priceRow.setAlignmentX(Component.LEFT_ALIGNMENT);

        info.add(category);
        info.add(Box.createVerticalStrut(4));
        info.add(name);
        info.add(Box.createVerticalStrut(10));
        info.add(priceRow);

        JPanel card = new JPanel(new BorderLayout()) {
            @Override
            protected void paintComponent(Graphics g) {
                Graphics2D g2 = (Graphics2D) g.create();
                g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                g2.setColor(getBackground());
                g2.fillRoundRect(0, 0, getWidth(), getHeight(), 18, 18);
                g2.dispose();
            }
        };
        card.setOpaque(false);
        card.setBackground(new Color(255, 255, 255, 245));
        card.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        card.add(photo, BorderLayout.CENTER);
        card.add(info, BorderLayout.SOUTH);
        card.setBorder(cardBorder(false));

        attachClick(card, new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                productCombo.setSelectedItem(p);
            }
        });
        return card;
    }

    /** Draws a picture so it always fills the whole card width (cropping the edges if needed). */
    private static class PhotoPanel extends JComponent {
        private final Image image;
        private BufferedImage rendered;   // rounded, ready-to-blit copy for the current size

        PhotoPanel(Image image) {
            this.image = image;
            setPreferredSize(new Dimension(200, 150));
        }

        private BufferedImage render(int w, int h) {
            BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2 = out.createGraphics();
            g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g2.setColor(Color.BLACK);
            g2.fill(new RoundRectangle2D.Double(0, 0, w, h, 12, 12));      // rounded mask
            g2.setComposite(AlphaComposite.SrcIn);
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            int iw = image.getWidth(null), ih = image.getHeight(null);
            double scale = Math.max((double) w / iw, (double) h / ih);
            int sw = (int) Math.ceil(iw * scale), sh = (int) Math.ceil(ih * scale);
            g2.drawImage(image, (w - sw) / 2, (h - sh) / 2, sw, sh, null);
            g2.dispose();
            return out;
        }

        @Override
        protected void paintComponent(Graphics g) {
            Insets insets = getInsets();
            int availW = getWidth() - insets.left - insets.right;
            int availH = getHeight() - insets.top - insets.bottom;
            if (availW <= 0 || availH <= 0 || image.getWidth(null) <= 0 || image.getHeight(null) <= 0) return;
            if (rendered == null || rendered.getWidth() != availW || rendered.getHeight() != availH) {
                rendered = render(availW, availH);
            }
            g.drawImage(rendered, insets.left, insets.top, null);
        }
    }

    private void attachClick(Component c, MouseAdapter listener) {
        c.addMouseListener(listener);
        if (c instanceof Container) {
            for (Component child : ((Container) c).getComponents()) attachClick(child, listener);
        }
    }

    private javax.swing.border.Border cardBorder(boolean selected) {
        return BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(selected ? ACCENT : LINE, selected ? 2 : 1, true),
            BorderFactory.createEmptyBorder(2, 2, 2, 2)
        );
    }

    private void updateGallerySelection() {
        Product selected = (Product) productCombo.getSelectedItem();
        for (Map.Entry<Integer, JPanel> entry : cardMap.entrySet()) {
            boolean isSelected = selected != null && entry.getKey() == selected.getId();
            entry.getValue().setBorder(cardBorder(isSelected));
        }
    }

    // ---- order panel (right)

    private JPanel createOrderPanel() {
        quantityField = new JTextField("0", 5);
        quantityField.setHorizontalAlignment(SwingConstants.CENTER);
        quantityField.setFont(new Font("SansSerif", Font.BOLD, 14));
        addButton = button("Add to Cart", ACCENT, Color.WHITE);
        removeButton = button("Remove One", new Color(0x8A7A80), Color.WHITE);

        addButton.addActionListener(e -> addToCart());
        removeButton.addActionListener(e -> removeFromCart());

        JPanel qtyRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        qtyRow.setOpaque(false);
        qtyRow.add(new JLabel("Quantity:"));
        qtyRow.add(quantityField);
        qtyRow.add(addButton);
        qtyRow.add(removeButton);

        cartModel = new DefaultListModel<>();
        cartList = new JList<>(cartModel);
        cartList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        cartList.setFixedCellHeight(64);
        cartList.setCellRenderer(new DefaultListCellRenderer() {
            @Override
            public Component getListCellRendererComponent(JList<?> list, Object value, int index,
                                                          boolean isSelected, boolean cellHasFocus) {
                JLabel label = (JLabel) super.getListCellRendererComponent(list, value, index, isSelected, false);
                CartItem item = (CartItem) value;
                label.setIcon(photoFor(item.getProduct(), 52, 52));
                label.setIconTextGap(10);
                label.setText("<html><b>" + item.getProduct().getDescription() + "</b><br>"
                    + item.getQuantity() + " x " + String.format("%.2f", item.getProduct().getPrice())
                    + "  =  " + String.format("%.2f", item.getSubtotal()) + " EGP</html>");
                label.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));
                if (!isSelected) label.setBackground(index % 2 == 0 ? PANEL : new Color(0xFDF9F6));
                return label;
            }
        });

        previewArea = new JTextArea();
        previewArea.setEditable(false);
        previewArea.setFont(new Font("Monospaced", Font.PLAIN, 13));
        previewArea.setMargin(new Insets(10, 10, 10, 10));

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Shopping Cart", new JScrollPane(cartList));
        tabs.addTab("Order Preview", new JScrollPane(previewArea));

        clearButton = button("Clear Cart", new Color(0x8A7A80), Color.WHITE);
        confirmButton = button("Confirm Order", GOOD, Color.WHITE);
        confirmButton.setFont(confirmButton.getFont().deriveFont(Font.BOLD, 14f));
        clearButton.addActionListener(e -> clearCart());
        confirmButton.addActionListener(e -> confirmOrder());

        totalField = new JTextField("0.00", 9);
        totalField.setEditable(false);
        totalField.setHorizontalAlignment(SwingConstants.RIGHT);
        totalField.setFont(new Font("SansSerif", Font.BOLD, 20));
        totalField.setBorder(BorderFactory.createEmptyBorder(2, 6, 2, 6));
        totalField.setBackground(PANEL);

        JLabel totalLabel = new JLabel("Total:");
        totalLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
        JLabel egp = new JLabel("EGP");
        egp.setFont(new Font("SansSerif", Font.BOLD, 14));
        egp.setForeground(MUTED);

        JPanel totalRow = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        totalRow.setOpaque(false);
        totalRow.add(totalLabel);
        totalRow.add(totalField);
        totalRow.add(egp);

        JPanel actionRow = new JPanel(new GridLayout(1, 2, 10, 0));
        actionRow.setOpaque(false);
        actionRow.add(clearButton);
        actionRow.add(confirmButton);

        JPanel bottom = new JPanel(new GridLayout(2, 1, 0, 10));
        bottom.setOpaque(false);
        bottom.add(totalRow);
        bottom.add(actionRow);

        JLabel heading = new JLabel("Your Order");
        heading.setFont(new Font("SansSerif", Font.BOLD, 18));
        heading.setForeground(DARK);

        JPanel head = new JPanel(new BorderLayout(0, 8));
        head.setOpaque(false);
        head.add(heading, BorderLayout.NORTH);
        head.add(qtyRow, BorderLayout.CENTER);

        JPanel panel = new JPanel(new BorderLayout(0, 10));
        panel.setBackground(PANEL);
        panel.setPreferredSize(new Dimension(440, 100));
        panel.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(LINE, 1, true),
            BorderFactory.createEmptyBorder(14, 14, 14, 14)));
        panel.add(head, BorderLayout.NORTH);
        panel.add(tabs, BorderLayout.CENTER);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel createBottomPanel() {
        statusLabel = new JLabel("Ready.");
        statusLabel.setForeground(MUTED);
        statusLabel.setBorder(BorderFactory.createEmptyBorder(8, 22, 10, 22));
        JPanel panel = new JPanel(new BorderLayout());
        panel.setBackground(PANEL);
        panel.setBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, LINE));
        panel.add(statusLabel, BorderLayout.CENTER);
        return panel;
    }

    private JButton button(String text, Color bg, Color fg) {
        JButton b = new JButton(text);
        b.setBackground(bg);
        b.setForeground(fg);
        b.setFocusPainted(false);
        b.setOpaque(true);
        b.setContentAreaFilled(true);
        b.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));
        b.setFont(new Font("SansSerif", Font.BOLD, 12));
        b.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
        return b;
    }

    private void updateStats() {
        List<Product> all = inventory.getAllProducts();
        int low = 0;
        for (Product p : all) if (p.getStock() <= 5) low++;
        int units = 0;
        for (CartItem item : cart.getItems()) units += item.getQuantity();
        productsStat.setText(String.valueOf(all.size()));
        lowStockStat.setText(String.valueOf(low));
        cartUnitsStat.setText(String.valueOf(units));
        cartTotalStat.setText(String.format("%.2f EGP", cart.calculateTotal()));
    }

    // ---- product icons (custom photo by id/name if present, painted icon otherwise)

    private ImageIcon photoFor(Product p, int w, int h) {
        String key = p.getCategory() + "|" + p.getDescription() + "|" + p.getId() + "|" + w + "x" + h;
        ImageIcon cached = imageCache.get(key);
        if (cached != null) return cached;

        BufferedImage img = loadPhotoFile(p);

        BufferedImage out;
        if (img != null) {
            out = coverScale(img, w, h);
        } else if ("Yarn".equalsIgnoreCase(p.getCategory())) {
            List<String> extra = p.getExtraFields();
            String colorText = (extra != null && extra.size() > 1) ? extra.get(1) : p.getDescription();
            out = paintYarn(w, h, colorFor(colorText), true);
        } else {
            out = paintHook(w, h);
        }
        ImageIcon icon = new ImageIcon(out);
        imageCache.put(key, icon);
        return icon;
    }

    private BufferedImage loadPhotoFile(Product p) {
        String[] names = {String.valueOf(p.getId()), slug(p.getName())};
        for (String n : names) {
            if (n == null || n.isEmpty()) continue;
            for (String ext : new String[]{".png", ".jpg", ".jpeg"}) {
                BufferedImage img = readImageAnyWay(n + ext);
                if (img != null) return img;
            }
        }
        return null;
    }

    private String slug(String s) {
        if (s == null) return "";
        return s.toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-|-$", "");
    }

    private BufferedImage coverScale(BufferedImage src, int w, int h) {
        double scale = Math.max((double) w / src.getWidth(), (double) h / src.getHeight());
        int sw = (int) Math.ceil(src.getWidth() * scale);
        int sh = (int) Math.ceil(src.getHeight() * scale);
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.drawImage(src, (w - sw) / 2, (h - sh) / 2, sw, sh, null);
        g.dispose();
        return out;
    }

    private Color colorFor(String name) {
        String n = name == null ? "" : name.toLowerCase();
        String[][] table = {
            {"light pink", "F6B8CF"}, {"baby pink", "F6B8CF"}, {"hot pink", "E84A8A"}, {"pink", "F08DB0"},
            {"dark red", "8E1B2E"}, {"burgundy", "7A1F34"}, {"red", "D63A3A"},
            {"orange", "EF8A2F"}, {"peach", "F7B58F"}, {"coral", "F26B5B"},
            {"yellow", "F4D03F"}, {"mustard", "D9A81E"}, {"gold", "D4A62A"},
            {"mint", "9ADBC0"}, {"olive", "7D8B3A"}, {"green", "4FA36B"},
            {"turquoise", "35B7C4"}, {"teal", "2A8C8C"}, {"light blue", "9CCBEA"}, {"sky", "9CCBEA"},
            {"navy", "22355E"}, {"blue", "3F6FD1"},
            {"lavender", "B7A6E0"}, {"lilac", "C9A8E0"}, {"purple", "7E4BB5"}, {"violet", "7E4BB5"},
            {"beige", "D9C3A0"}, {"cream", "F2E6CC"}, {"brown", "8A5A3B"}, {"tan", "C49A6C"},
            {"white", "F7F5F2"}, {"black", "2B2B2E"}, {"grey", "9AA0A6"}, {"gray", "9AA0A6"}
        };
        for (String[] row : table) {
            if (n.contains(row[0])) return new Color(Integer.parseInt(row[1], 16));
        }
        float hue = (Math.abs(n.hashCode()) % 360) / 360f;
        return Color.getHSBColor(hue, 0.45f, 0.85f);
    }

    private BufferedImage paintYarn(int w, int h, Color base, boolean withBackground) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);

        if (withBackground) {
            Color tint = blend(base, new Color(0xFBF3EC), 0.82f);
            g.setPaint(new GradientPaint(0, 0, tint, w, h, blend(base, new Color(0xFFFFFF), 0.9f)));
            g.fillRect(0, 0, w, h);
        }

        double d = Math.min(w, h) * 0.66;
        double cx = w * 0.46, cy = h * 0.48;
        Ellipse2D ball = new Ellipse2D.Double(cx - d / 2, cy - d / 2, d, d);

        // soft shadow
        g.setColor(new Color(0, 0, 0, 40));
        g.fill(new Ellipse2D.Double(cx - d * 0.45, cy + d * 0.40, d * 0.9, d * 0.14));

        // loose thread
        Color dark = blend(base, Color.BLACK, 0.78f);
        g.setStroke(new BasicStroke((float) Math.max(2, d * 0.035), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(base);
        g.draw(new CubicCurve2D.Double(cx + d * 0.30, cy + d * 0.40, cx + d * 0.7, cy + d * 0.62,
            cx + d * 0.55, cy + d * 0.30, w * 0.94, cy + d * 0.52));

        // ball body
        g.setPaint(new RadialGradientPaint(new java.awt.geom.Point2D.Double(cx - d * 0.18, cy - d * 0.22), (float) (d * 0.75),
            new float[]{0f, 0.55f, 1f},
            new Color[]{blend(base, Color.WHITE, 0.65f), base, blend(base, Color.BLACK, 0.7f)}));
        g.fill(ball);

        // wound strands
        Shape oldClip = g.getClip();
        g.setClip(ball);
        g.setStroke(new BasicStroke((float) Math.max(1.2, d * 0.014)));
        g.setColor(new Color(dark.getRed(), dark.getGreen(), dark.getBlue(), 150));
        g.translate(cx, cy);
        for (int angle : new int[]{35, -40, 80}) {
            g.rotate(Math.toRadians(angle));
            for (int i = -4; i <= 4; i++) {
                double ew = d * (1.05 - Math.abs(i) * 0.02);
                double eh = d * 0.30;
                g.draw(new Ellipse2D.Double(-ew / 2, -eh / 2 + i * d * 0.085, ew, eh));
            }
            g.rotate(-Math.toRadians(angle));
        }
        g.translate(-cx, -cy);
        g.setClip(oldClip);

        // highlight
        g.setColor(new Color(255, 255, 255, 70));
        g.fill(new Ellipse2D.Double(cx - d * 0.30, cy - d * 0.36, d * 0.30, d * 0.18));
        g.dispose();
        return img;
    }

    private BufferedImage paintHook(int w, int h) {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setPaint(new GradientPaint(0, 0, new Color(0xF5EDE6), w, h, new Color(0xFFFFFF)));
        g.fillRect(0, 0, w, h);

        double len = Math.min(w, h) * 1.25;
        g.translate(w / 2.0, h / 2.0);
        g.rotate(Math.toRadians(-35));
        g.setColor(new Color(0, 0, 0, 30));
        g.fill(new RoundRectangle2D.Double(-len / 2 + 3, -len * 0.035 + 5, len, len * 0.07, len * 0.07, len * 0.07));
        // handle
        g.setColor(ACCENT);
        g.fill(new RoundRectangle2D.Double(-len / 2, -len * 0.045, len * 0.42, len * 0.09, len * 0.09, len * 0.09));
        // shaft
        g.setPaint(new GradientPaint(0, (float) (-len * 0.02), new Color(0xE8E8EC), 0, (float) (len * 0.02), new Color(0x9A9AA2)));
        g.fill(new RoundRectangle2D.Double(-len * 0.08, -len * 0.02, len * 0.55, len * 0.04, len * 0.04, len * 0.04));
        // hook tip
        g.setColor(new Color(0xB9B9C1));
        g.setStroke(new BasicStroke((float) (len * 0.035), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Arc2D.Double(len * 0.36, -len * 0.09, len * 0.12, len * 0.12, 20, 240, Arc2D.OPEN));
        g.dispose();
        return img;
    }

    private Color blend(Color a, Color b, float keepA) {
        float k = Math.max(0f, Math.min(1f, keepA));
        return new Color(
            Math.round(a.getRed() * k + b.getRed() * (1 - k)),
            Math.round(a.getGreen() * k + b.getGreen() * (1 - k)),
            Math.round(a.getBlue() * k + b.getBlue() * (1 - k)));
    }

    // ---------------------------------------------------------------- products

    private void editSelectedProduct() {
        Product selected = (Product) productCombo.getSelectedItem();
        if (selected == null) {
            showError(this, "Please select a product to edit.");
            return;
        }
        showProductDialog(selected);
    }

    private void showProductDialog(Product existing) {
        boolean isEdit = existing != null;

        JDialog dialog = new JDialog(this, isEdit ? "Edit Product (ID: " + existing.getId() + ")" : "Add New Product", true);
        dialog.setSize(460, 340);
        dialog.setLocationRelativeTo(this);
        dialog.setLayout(new BorderLayout(10, 10));

        JComboBox<String> typeCombo = new JComboBox<>(new String[]{"Yarn", "Tool"});
        JTextField priceField = new JTextField(isEdit ? String.valueOf(existing.getPrice()) : "");
        JTextField stockField = new JTextField(isEdit ? String.valueOf(existing.getStock()) : "");
        JComboBox<String> materialCombo = new JComboBox<>(YARN_MATERIALS);
        JTextField colorField = new JTextField();
        JTextField toolNameField = new JTextField();

        final File[] selectedImageFile = {null};
        JLabel imagePreviewLabel = new JLabel("No custom image selected", SwingConstants.LEFT);
        imagePreviewLabel.setFont(new Font("SansSerif", Font.PLAIN, 11));
        imagePreviewLabel.setForeground(MUTED);
        JButton chooseImageBtn = new JButton("Choose Image...");

        if (isEdit) {
            BufferedImage currentImg = loadPhotoFile(existing);
            if (currentImg != null) {
                imagePreviewLabel.setIcon(new ImageIcon(coverScale(currentImg, 36, 36)));
                imagePreviewLabel.setText("Current image loaded");
            }
        }

        chooseImageBtn.addActionListener(e -> {
            JFileChooser chooser = new JFileChooser();
            chooser.setDialogTitle("Select Product Image");
            chooser.setFileFilter(new FileNameExtensionFilter("Images (PNG, JPG, JPEG)", "png", "jpg", "jpeg"));
            if (chooser.showOpenDialog(dialog) == JFileChooser.APPROVE_OPTION) {
                File chosen = chooser.getSelectedFile();
                try {
                    BufferedImage test = ImageIO.read(chosen);
                    if (test == null) {
                        showError(dialog, "Please choose a valid image file.");
                        return;
                    }
                    selectedImageFile[0] = chosen;
                    imagePreviewLabel.setIcon(new ImageIcon(coverScale(test, 36, 36)));
                    imagePreviewLabel.setText(chosen.getName());
                } catch (Exception ex) {
                    showError(dialog, "Could not read image: " + ex.getMessage());
                }
            }
        });

        JPanel imageRow = new JPanel(new BorderLayout(8, 0));
        imageRow.add(chooseImageBtn, BorderLayout.WEST);
        imageRow.add(imagePreviewLabel, BorderLayout.CENTER);

        CardLayout cards = new CardLayout();
        JPanel detailsPanel = new JPanel(cards);

        JPanel yarnPanel = new JPanel(new GridLayout(2, 2, 8, 8));
        yarnPanel.add(new JLabel("Material:"));
        yarnPanel.add(materialCombo);
        yarnPanel.add(new JLabel("Color:"));
        yarnPanel.add(colorField);

        JPanel toolPanel = new JPanel(new GridLayout(1, 2, 8, 8));
        toolPanel.add(new JLabel("Tool Name:"));
        toolPanel.add(toolNameField);

        detailsPanel.add(yarnPanel, "Yarn");
        detailsPanel.add(toolPanel, "Tool");

        if (isEdit) {
            String category = existing.getCategory();
            typeCombo.setSelectedItem(category);
            typeCombo.setEnabled(false);
            if ("Yarn".equalsIgnoreCase(category)) {
                List<String> extra = existing.getExtraFields();   // [material, color]
                if (extra != null && extra.size() > 0) materialCombo.setSelectedItem(extra.get(0));
                if (extra != null && extra.size() > 1) colorField.setText(extra.get(1));
            } else {
                toolNameField.setText(existing.getName());
            }
            cards.show(detailsPanel, category);
        } else {
            typeCombo.addActionListener(e -> cards.show(detailsPanel, (String) typeCombo.getSelectedItem()));
        }

        JPanel form = new JPanel(new GridLayout(5, 2, 8, 8));
        form.setBorder(BorderFactory.createEmptyBorder(12, 12, 5, 12));
        form.add(new JLabel("Category:"));
        form.add(typeCombo);
        form.add(new JLabel("Price (EGP):"));
        form.add(priceField);
        form.add(new JLabel(isEdit ? "Stock:" : "Initial Stock:"));
        form.add(stockField);
        form.add(new JLabel("Details:"));
        form.add(detailsPanel);
        form.add(new JLabel("Product Photo:"));
        form.add(imageRow);

        JButton saveBtn = new JButton(isEdit ? "Update" : "Save");
        JButton cancelBtn = new JButton("Cancel");
        JPanel btns = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        btns.add(saveBtn);
        btns.add(cancelBtn);

        cancelBtn.addActionListener(e -> dialog.dispose());
        saveBtn.addActionListener(e -> {
            try {
                double price = Double.parseDouble(priceField.getText().trim());
                int stock = Integer.parseInt(stockField.getText().trim());
                int id = isEdit ? existing.getId() : inventory.getNextProductId();
                String type = (String) typeCombo.getSelectedItem();

                String name = "";
                List<String> extra = Collections.emptyList();
                if ("Yarn".equalsIgnoreCase(type)) {
                    String color = colorField.getText().trim();
                    if (color.isEmpty()) throw new IllegalArgumentException("Please enter the yarn color.");
                    extra = Arrays.asList((String) materialCombo.getSelectedItem(), color);
                } else {
                    name = toolNameField.getText().trim();
                    if (name.isEmpty()) throw new IllegalArgumentException("Please enter the tool name.");
                }

                Product product = productFactory.create(type, id, name, price, stock, extra);
                if (isEdit) inventory.updateProduct(product);
                else inventory.addProduct(product);

                if (selectedImageFile[0] != null) {
                    saveProductImage(id, selectedImageFile[0]);
                }

                boolean cartChanged = cart.syncWithInventory(inventory);
                refreshProducts();
                productCombo.setSelectedItem(product);
                refreshCart();
                statusLabel.setText(isEdit ? "Product updated in inventory.csv." : "New product added to inventory.csv.");
                dialog.dispose();
                if (cartChanged) showCartChanged();
            } catch (NumberFormatException ex) {
                showError(dialog, "Please enter valid numbers for price and stock.");
            } catch (RuntimeException ex) {
                showError(dialog, ex.getMessage());
            }
        });

        dialog.add(form, BorderLayout.CENTER);
        dialog.add(btns, BorderLayout.SOUTH);
        dialog.setVisible(true);
    }

    private void deleteSelectedProduct() {
        Product selected = (Product) productCombo.getSelectedItem();
        if (selected == null) {
            showError(this, "Please select a product to delete.");
            return;
        }
        int choice = JOptionPane.showConfirmDialog(
            this, "Delete " + selected.getDescription() + "?", "Delete Product", JOptionPane.YES_NO_OPTION
        );
        if (choice == JOptionPane.YES_OPTION) {
            try {
                inventory.deleteProduct(selected.getId());
                boolean cartChanged = cart.syncWithInventory(inventory);
                refreshProducts();
                refreshCart();
                statusLabel.setText("Product deleted and inventory.csv updated.");
                if (cartChanged) showCartChanged();
            } catch (RuntimeException ex) {
                showError(this, ex.getMessage());
            }
        }
    }

    private void refreshProducts() {
        Product prev = (Product) productCombo.getSelectedItem();
        productCombo.removeAllItems();
        ArrayList<Product> all = inventory.getAllProducts();
        for (Product p : all) {
            productCombo.addItem(p);
            if (prev != null && p.getId() == prev.getId()) {
                productCombo.setSelectedItem(p);
            }
        }
        boolean hasProducts = !all.isEmpty();
        editProductButton.setEnabled(hasProducts);
        deleteProductButton.setEnabled(hasProducts);
        rebuildGallery(all);
        updateStats();
    }

    // ---------------------------------------------------------------- cart

    private void addToCart() {
        try {
            Product selected = (Product) productCombo.getSelectedItem();
            int qty = Integer.parseInt(quantityField.getText().trim());
            cart.addProduct(selected, qty);
            refreshCart();
            quantityField.setText("0");
            statusLabel.setText("Product added successfully.");
        } catch (NumberFormatException e) {
            showError(this, "Please enter a valid whole number.");
        } catch (IllegalArgumentException e) {
            showError(this, e.getMessage());
        }
    }

    private void removeFromCart() {
        CartItem selected = cartList.getSelectedValue();
        if (selected == null) {
            showError(this, "Please select a product from the cart.");
            return;
        }
        try {
            cart.removeOne(selected.getProduct().getId());
            refreshCart();
            statusLabel.setText("One unit removed successfully.");
        } catch (IllegalArgumentException e) {
            showError(this, e.getMessage());
        }
    }

    private void clearCart() {
        if (!cart.isEmpty() && JOptionPane.showConfirmDialog(
            this, "Clear the cart?", "Clear Cart", JOptionPane.YES_NO_OPTION
        ) == JOptionPane.YES_OPTION) {
            cart.clear();
            refreshCart();
            statusLabel.setText("Cart cleared.");
        }
    }

    private void refreshCart() {
        cartModel.clear();
        StringBuilder sb = new StringBuilder("CROCHET YARN SHOP\n==============================\n\nSelected Products:\n\n");
        for (CartItem item : cart.getItems()) {
            cartModel.addElement(item);
            sb.append(item.getProduct().getDescription())
              .append("\nQuantity: ").append(item.getQuantity())
              .append("\nUnit Price: ").append(item.getProduct().getPrice()).append(" EGP")
              .append("\nSubtotal: ").append(String.format("%.2f", item.getSubtotal())).append(" EGP")
              .append("\n------------------------------\n");
        }
        if (cart.isEmpty()) {
            sb.append("Your cart is empty.\n");
        }
        String total = String.format("%.2f", cart.calculateTotal());
        sb.append("\n==============================\nTOTAL: ").append(total).append(" EGP\n");
        previewArea.setText(sb.toString());
        totalField.setText(total);
        updateStats();
    }

    // ---------------------------------------------------------------- order

    private void confirmOrder() {
        if (cart.isEmpty()) {
            showError(this, "Your cart is empty. Add products first.");
            return;
        }
        double total = cart.calculateTotal();
        if (JOptionPane.showConfirmDialog(
            this, "Confirm this order?\nTotal: " + String.format("%.2f", total) + " EGP", "Confirm Order", JOptionPane.YES_NO_OPTION
        ) != JOptionPane.YES_OPTION) {
            return;
        }

        List<CartItem> orderItems = new ArrayList<>();
        for (CartItem item : cart.getItems()) {
            orderItems.add(new CartItem(item.getProduct(), item.getQuantity()));
        }

        // Step 1 (fast): reserve the stock in memory. All or nothing.
        try {
            inventory.confirmPurchase(orderItems);
        } catch (IllegalStateException e) {
            boolean cartChanged = cart.syncWithInventory(inventory);
            showError(this, e.getMessage());
            refreshProducts();
            refreshCart();
            if (cartChanged) showCartChanged();
            return;
        }

        // Step 2 (slow): write the files on a background thread so the window does not freeze.
        setControlsEnabled(false);
        statusLabel.setText("Saving order...");

        new SwingWorker<Void, Void>() {
            @Override
            protected Void doInBackground() throws Exception {
                try {
                    inventory.saveInventory();
                    orderManager.saveOrder(orderItems, total);
                } catch (Exception e) {
                    inventory.rollbackPurchase(orderItems);   // give the stock back
                    try {
                        inventory.saveInventory();            // best effort: keep the file in sync
                    } catch (RuntimeException ignored) {
                    }
                    throw e;
                }
                return null;
            }

            @Override
            protected void done() {
                setControlsEnabled(true);
                try {
                    get();
                    cart.clear();
                    refreshProducts();
                    refreshCart();
                    statusLabel.setText("Order confirmed and saved successfully!");
                    JOptionPane.showMessageDialog(
                        MainFrame.this,
                        "Your order has been saved successfully!\nTotal: " + String.format("%.2f", total) + " EGP\n\nFiles:\ncrochet_orders.txt\ninventory.csv",
                        "Order Completed",
                        JOptionPane.INFORMATION_MESSAGE
                    );
                } catch (Exception e) {
                    Throwable reason = (e.getCause() != null) ? e.getCause() : e;
                    statusLabel.setText("Error while saving the order.");
                    showError(MainFrame.this, "Could not save the order. The stock was restored, you can try again.\n" + reason.getMessage());
                    refreshProducts();
                    refreshCart();
                }
            }
        }.execute();
    }

    private void setControlsEnabled(boolean enabled) {
        boolean hasProducts = productCombo.getItemCount() > 0;
        newProductButton.setEnabled(enabled);
        editProductButton.setEnabled(enabled && hasProducts);
        deleteProductButton.setEnabled(enabled && hasProducts);
        confirmButton.setEnabled(enabled);
        addButton.setEnabled(enabled);
        removeButton.setEnabled(enabled);
        clearButton.setEnabled(enabled);
    }

    private void showError(Component parent, String message) {
        JOptionPane.showMessageDialog(parent, message, "Error", JOptionPane.ERROR_MESSAGE);
    }

    private void showCartChanged() {
        JOptionPane.showMessageDialog(this,
            "Your cart was updated because the stock or the products changed.",
            "Cart Updated", JOptionPane.INFORMATION_MESSAGE);
    }
}