-- Idempotent development catalog fixture for shringara_interiors_db.
USE shringara_interiors_db;

INSERT INTO categories (category_name, description, image_url) VALUES
  ('Furniture', 'Furniture for thoughtful interiors.', 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=900&q=85'),
  ('Lighting', 'Lighting for thoughtful interiors.', 'https://images.unsplash.com/photo-1507473885765-e6ed057f782c?auto=format&fit=crop&w=900&q=85'),
  ('Wall Decor', 'Wall Decor for thoughtful interiors.', 'https://images.unsplash.com/photo-1579783902614-a3fb3927b6a5?auto=format&fit=crop&w=900&q=85'),
  ('Decorative Accessories', 'Decorative Accessories for thoughtful interiors.', 'https://images.unsplash.com/photo-1578500494198-246f612d3b3d?auto=format&fit=crop&w=900&q=85'),
  ('Rugs & Textiles', 'Rugs & Textiles for thoughtful interiors.', 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=900&q=85'),
  ('Art & Objects', 'Art & Objects for thoughtful interiors.', 'https://images.unsplash.com/photo-1578749556568-bc2c40e68b61?auto=format&fit=crop&w=900&q=85')
AS incoming
ON DUPLICATE KEY UPDATE description=incoming.description, image_url=incoming.image_url;

INSERT INTO products (category_id, sku, product_name, description, price, rating, stock, material, dimensions, care_instructions, is_new, is_featured, status) VALUES
  ((SELECT category_id FROM categories WHERE category_name='Furniture'), 'SI-FU-0001', 'Aria Lounge Chair', 'A sculptural silhouette, generous curves and a softly textured boucle invite you to slow down.', 48900.00, 4.9, 8, 'Solid ash wood, boucle upholstery', '78 x 82 x 76 cm', 'Vacuum gently with an upholstery attachment. Blot spills immediately.', TRUE, TRUE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Decorative Accessories'), 'SI-DE-0002', 'Noor Ceramic Vase', 'Hand-formed stoneware with a quietly expressive shape and a soft matte glaze.', 4200.00, 4.8, 20, 'Hand-glazed stoneware', '18 x 18 x 28 cm', 'Wipe with a soft damp cloth. Hand wash only.', FALSE, TRUE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Lighting'), 'SI-LI-0003', 'Veda Pendant Light', 'A softly diffused glow through a generous handwoven shade, made for slow evenings.', 16900.00, 4.9, 6, 'Woven cane, brass hardware', '42 x 42 x 38 cm', 'Dust with a dry microfiber cloth. Professional installation recommended.', TRUE, TRUE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Furniture'), 'SI-FU-0004', 'Mira Accent Table', 'A playful pedestal table that brings sculptural presence to even the smallest corner.', 12400.00, 4.7, 11, 'FSC-certified mango wood', '42 x 42 x 52 cm', 'Wipe clean with a dry cloth. Avoid prolonged direct sunlight.', FALSE, TRUE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Rugs & Textiles'), 'SI-RU-0005', 'Tara Handwoven Rug', 'A joyful, tactile foundation woven by artisans using natural cotton and wool.', 28900.00, 4.9, 5, 'Wool and organic cotton', '180 x 270 cm', 'Vacuum without a beater bar. Spot clean professionally.', TRUE, FALSE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Wall Decor'), 'SI-WA-0006', 'Aanya Decorative Mirror', 'An arched mirror framed in hand-finished warm metal for a little everyday theatre.', 21900.00, 4.8, 9, 'Powder-coated iron, glass', '60 x 90 cm', 'Clean glass with a lint-free cloth. Avoid abrasive cleaners.', FALSE, TRUE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Lighting'), 'SI-LI-0007', 'Zoya Floor Lamp', 'A confident, curving floor lamp that pools a warm light exactly where you need it.', 24700.00, 4.8, 7, 'Brushed brass, linen shade', '38 x 38 x 158 cm', 'Dust regularly. Wipe metal with a dry soft cloth.', FALSE, FALSE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Furniture'), 'SI-FU-0008', 'Ishaan Wooden Console', 'An architectural console with rounded edges and a beautifully visible grain.', 36900.00, 4.9, 4, 'Solid reclaimed teak', '140 x 38 x 82 cm', 'Use coasters and wipe spills promptly.', TRUE, TRUE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Furniture'), 'SI-FU-0009', 'Riva Accent Chair', 'A modern heirloom with a curved back and a vibrant, richly woven upholstery.', 42500.00, 4.8, 3, 'Oak, performance linen', '74 x 78 x 80 cm', 'Professional upholstery cleaning recommended.', FALSE, FALSE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Lighting'), 'SI-LI-0010', 'Meera Table Lamp', 'A petite ceramic base and pleated shade turn an ordinary side table into a moment.', 8900.00, 4.7, 14, 'Ceramic, cotton', '28 x 28 x 46 cm', 'Dust shade with a clean, dry brush.', FALSE, TRUE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Furniture'), 'SI-FU-0011', 'Aarav Side Table', 'A compact accent in richly stained wood, designed to gather books and cups close.', 11200.00, 4.6, 16, 'Mango wood', '45 x 45 x 48 cm', 'Wipe with a soft dry cloth.', FALSE, FALSE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Art & Objects'), 'SI-AR-0012', 'Nila Ceramic Sculpture', 'A one-of-a-kind abstract form finished in a deep, saturated cobalt glaze.', 5400.00, 5.0, 5, 'Studio-fired ceramic', '20 x 16 x 31 cm', 'Wipe gently with a dry cloth.', TRUE, TRUE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Wall Decor'), 'SI-WA-0013', 'Vanya Wall Art', 'Layered abstract forms in earthy pigments, composed to bring a room into focus.', 14200.00, 4.8, 10, 'Giclée print, oak frame', '60 x 80 cm', 'Keep away from direct sunlight and moisture.', FALSE, FALSE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Furniture'), 'SI-FU-0014', 'Kabir Lounge Table', 'A bold, low-profile centerpiece with a smooth top and rounded sculptural legs.', 31900.00, 4.9, 6, 'Solid mango wood', '100 x 60 x 38 cm', 'Use coasters; clean with a soft damp cloth.', FALSE, TRUE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Decorative Accessories'), 'SI-DE-0015', 'Diya Decorative Bowl', 'A softly irregular catchall with a burnished interior and artisan-made character.', 3200.00, 4.7, 22, 'Hand-hammered brass', '24 x 24 x 8 cm', 'Polish with a brass-safe cloth. Not food safe.', FALSE, FALSE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Rugs & Textiles'), 'SI-RU-0016', 'Reva Cushion Set', 'Two richly textured cushions in a warm, layered palette that makes a sofa feel lived in.', 5900.00, 4.8, 18, 'Cotton slub, feather blend', '45 x 45 cm (set of 2)', 'Covers are removable; dry clean recommended.', TRUE, FALSE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Lighting'), 'SI-LI-0017', 'Ira Pendant Lamp', 'A luminous pendant with a hand-shaped silhouette that casts a soft, generous glow.', 19400.00, 4.9, 4, 'Opal glass, aged brass', '32 x 32 x 34 cm', 'Clean glass with a soft lint-free cloth.', FALSE, FALSE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Furniture'), 'SI-FU-0018', 'Anaya Bookshelf', 'Open shelving that turns the books and objects you love into a living display.', 52900.00, 4.8, 3, 'Solid oak, cane webbing', '90 x 35 x 180 cm', 'Anchor to the wall. Dust with a soft dry cloth.', TRUE, TRUE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Furniture'), 'SI-FU-0019', 'Vihaan Console', 'A striking entryway piece balancing clean geometry with warm, honest materials.', 44800.00, 4.9, 2, 'Sheesham wood, cane', '135 x 38 x 80 cm', 'Keep dry and away from direct heat.', FALSE, FALSE, 'ACTIVE'),
  ((SELECT category_id FROM categories WHERE category_name='Lighting'), 'SI-LI-0020', 'Myra Floor Lamp', 'A graceful reading light with a refined profile and a warm, adjustable pool of light.', 22900.00, 4.7, 7, 'Powder-coated steel, linen', '35 x 35 x 152 cm', 'Wipe clean with a dry microfiber cloth.', FALSE, FALSE, 'ACTIVE')
AS incoming
ON DUPLICATE KEY UPDATE category_id=incoming.category_id, product_name=incoming.product_name, description=incoming.description, price=incoming.price, rating=incoming.rating, stock=incoming.stock, material=incoming.material, dimensions=incoming.dimensions, care_instructions=incoming.care_instructions, is_new=incoming.is_new, is_featured=incoming.is_featured, status=incoming.status;

INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-FU-0001'), 'https://images.unsplash.com/photo-1567538096630-e0c55bd6374c?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-FU-0001'), 'https://images.unsplash.com/photo-1598300053653-3bb9c8d9b8a5?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-DE-0002'), 'https://images.unsplash.com/photo-1578500494198-246f612d3b3d?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-DE-0002'), 'https://images.unsplash.com/photo-1578749556568-bc2c40e68b61?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-LI-0003'), 'https://images.unsplash.com/photo-1507473885765-e6ed057f782c?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-LI-0003'), 'https://images.unsplash.com/photo-1507473885765-e6ed057f782c?auto=format&fit=crop&w=900&q=85&sat=-30', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-FU-0004'), 'https://images.unsplash.com/photo-1499933374294-4584851497cc?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-FU-0004'), 'https://images.unsplash.com/photo-1499933374294-4584851497cc?auto=format&fit=crop&w=900&q=85&sat=15', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-RU-0005'), 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-RU-0005'), 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=900&q=85&sat=20', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-WA-0006'), 'https://images.unsplash.com/photo-1618221195710-dd6b41faaea6?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-WA-0006'), 'https://images.unsplash.com/photo-1618221195710-dd6b41faaea6?auto=format&fit=crop&w=900&q=85&sat=10', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-LI-0007'), 'https://images.unsplash.com/photo-1507473885765-e6ed057f782c?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-LI-0007'), 'https://images.unsplash.com/photo-1507473885765-e6ed057f782c?auto=format&fit=crop&w=900&q=85&sat=35', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-FU-0008'), 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-FU-0008'), 'https://images.unsplash.com/photo-1600607687939-ce8a6c25118c?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-FU-0009'), 'https://images.unsplash.com/photo-1567538096630-e0c55bd6374c?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-FU-0009'), 'https://images.unsplash.com/photo-1598300053653-3bb9c8d9b8a5?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-LI-0010'), 'https://images.unsplash.com/photo-1507473885765-e6ed057f782c?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-LI-0010'), 'https://images.unsplash.com/photo-1513506003901-1e6a229e2d15?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-FU-0011'), 'https://images.unsplash.com/photo-1499933374294-4584851497cc?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-FU-0011'), 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-AR-0012'), 'https://images.unsplash.com/photo-1578749556568-bc2c40e68b61?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-AR-0012'), 'https://images.unsplash.com/photo-1578500494198-246f612d3b3d?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-WA-0013'), 'https://images.unsplash.com/photo-1579783902614-a3fb3927b6a5?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-WA-0013'), 'https://images.unsplash.com/photo-1579783902614-a3fb3927b6a5?auto=format&fit=crop&w=900&q=85&sat=-10', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-FU-0014'), 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-FU-0014'), 'https://images.unsplash.com/photo-1600607687939-ce8a6c25118c?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-DE-0015'), 'https://images.unsplash.com/photo-1578500494198-246f612d3b3d?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-DE-0015'), 'https://images.unsplash.com/photo-1578749556568-bc2c40e68b61?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-RU-0016'), 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-RU-0016'), 'https://images.unsplash.com/photo-1616486338812-3dadae4b4ace?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-LI-0017'), 'https://images.unsplash.com/photo-1513506003901-1e6a229e2d15?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-LI-0017'), 'https://images.unsplash.com/photo-1507473885765-e6ed057f782c?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-FU-0018'), 'https://images.unsplash.com/photo-1600607687939-ce8a6c25118c?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-FU-0018'), 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-FU-0019'), 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-FU-0019'), 'https://images.unsplash.com/photo-1600607687939-ce8a6c25118c?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;
INSERT INTO product_images (product_id, image_url, is_primary) VALUES
  ((SELECT product_id FROM products WHERE sku='SI-LI-0020'), 'https://images.unsplash.com/photo-1513506003901-1e6a229e2d15?auto=format&fit=crop&w=900&q=85', TRUE),
  ((SELECT product_id FROM products WHERE sku='SI-LI-0020'), 'https://images.unsplash.com/photo-1507473885765-e6ed057f782c?auto=format&fit=crop&w=900&q=85', FALSE)
AS incoming
ON DUPLICATE KEY UPDATE is_primary=incoming.is_primary;

INSERT INTO collections (collection_name, description, image_url, display_order) VALUES
  ('Modern Heritage', 'Rooted in craft. Made for the way we live now.', 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=1000&q=85', 1),
  ('Quiet Luxury', 'The considered details that make a space feel like yours.', 'https://images.unsplash.com/photo-1600607687939-ce8a6c25118c?auto=format&fit=crop&w=1000&q=85', 2),
  ('Earth & Form', 'Natural textures, expressive silhouettes, timeless warmth.', 'https://images.unsplash.com/photo-1616486338812-3dadae4b4ace?auto=format&fit=crop&w=1000&q=85', 3),
  ('Contemporary India', 'A fresh perspective on the materials and makers we love.', 'https://images.unsplash.com/photo-1600210492486-724fe5c67fb0?auto=format&fit=crop&w=1000&q=85', 4),
  ('Warm Minimalism', 'Less, with feeling. Space to breathe and room to belong.', 'https://images.unsplash.com/photo-1600607687939-ce8a6c25118c?auto=format&fit=crop&w=1000&q=85', 5)
AS incoming
ON DUPLICATE KEY UPDATE description=incoming.description, image_url=incoming.image_url, display_order=incoming.display_order;
