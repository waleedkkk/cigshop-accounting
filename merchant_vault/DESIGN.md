# Design System Specification: The Architectural Authority

## 1. Overview & Creative North Star: "The Precision Monolith"
This design system is built on the philosophy of **The Precision Monolith**. In high-end accounting and inventory management, users require a sense of absolute stability (the Monolith) combined with agile, vibrant data visualization (Precision). 

To move beyond the "SaaS Template" look, this system utilizes **Architectural Layering**. We eschew traditional borders in favor of tonal shifts, creating a UI that feels carved from a single block of premium material. We prioritize intentional asymmetry—using large-scale editorial typography and generous white space—to break the rigid grid, ensuring the interface feels like a bespoke financial dashboard rather than a generic spreadsheet.

---

## 2. Colors & Surface Architecture
The palette is anchored by deep, authoritative Navy tones and punctuated by a "Vibrant Heat" Orange.

### Color Tokens
*   **Primary (The Anchor):** `primary: #000613` | `primary_container: #001f3f` (Navy Blue)
*   **Secondary (The Pulse):** `secondary: #a04100` | `secondary_container: #ff7a2e` (Dark Orange)
*   **Surface Neutrals:** `surface: #faf9fc` | `surface_container_low: #f4f3f6` | `surface_container_highest: #e3e2e5`

### The "No-Line" Rule
**Explicit Instruction:** Do not use 1px solid borders to define sections. Layout boundaries must be established via background color shifts. A dashboard widget should not be a "boxed" element; it should be a `surface_container_lowest` card resting on a `surface_container_low` background.

### Surface Hierarchy & Nesting
Treat the UI as a series of physical layers.
1.  **Base Layer:** `surface` (The foundation).
2.  **Sectional Layer:** `surface_container_low` (Sidebar or Background groupings).
3.  **Active Layer:** `surface_container_lowest` (#FFFFFF) (High-priority interactive cards).

### The "Glass & Gradient" Rule
To add soul to the "Monolith," use subtle gradients for primary actions. A button should not just be flat navy; it should transition from `primary` to `primary_container` at a 135-degree angle. For floating overlays (e.g., inventory previews), use **Glassmorphism**: `surface_container_lowest` at 85% opacity with a 16px backdrop blur.

---

## 3. Typography: Editorial Authority
We use **Plus Jakarta Sans** exclusively. The weight distribution is the key to achieving a high-end feel.

*   **Display (The Statement):** `display-lg` (3.5rem) should be used for high-level financial totals. Tighten the letter-spacing by -2% for a "Swiss-style" impact.
*   **Headlines (The Anchor):** `headline-md` (1.75rem) defines the start of major modules. Use Medium weight to maintain authority.
*   **Body (The Utility):** `body-md` (0.875rem) is for data density. Keep line height at 1.5 to ensure readability in complex ledger views.
*   **Labels (The Detail):** `label-md` (0.75rem) should always be in Semi-Bold when paired with numeric data to ensure the "Inventory Count" is as legible as the "Product Name."

---

## 4. Elevation & Depth: Tonal Layering
Depth is communicated through light, not lines.

*   **The Layering Principle:** Instead of shadows, use `surface_container_high` to lift an element. If a user "picks up" an item in the inventory, transition the container from `low` to `highest`.
*   **Ambient Shadows:** Use shadows only for temporary floating elements (Modals, Tooltips). 
    *   *Spec:* `0px 12px 32px rgba(26, 28, 30, 0.06)` (A tinted, low-opacity shadow using `on_surface`).
*   **The "Ghost Border" Fallback:** If accessibility requires a container definition (e.g., in a high-density data grid), use a `outline_variant` at 15% opacity. Never use 100% opaque borders.

---

## 5. Components

### Buttons & Interaction
*   **Primary Action:** `secondary` (Dark Orange) background with `on_secondary` text. Apply a subtle inner-glow on hover.
*   **Secondary Action:** `primary_container` (Navy) with `on_primary_container` text.
*   **Rounding:** Apply `DEFAULT` (0.5rem / 8px) for a professional, sharp look.

### Cards & Inventory Modules
*   **Strict Rule:** No dividers. Separate product list items using a 12px vertical spacing scale and a `surface_container_low` hover state that spans the full width of the container.
*   **Status Badges:** Use `secondary_fixed` for "In Stock" and `error_container` for "Low Stock." Badges should use the `full` (9999px) roundness scale to contrast against the sharp 8px corners of the UI.

### Input Fields
*   **Style:** Minimalist. No bottom line or full box. Use a subtle `surface_container_high` background with an 8px radius. Upon focus, the background transitions to `surface_container_lowest` with a 2px `secondary` (Orange) left-side accent "indicator" rather than a full border.

### Contextual Components for Fin-Tech
*   **The "Ledger Strip":** A high-density data list using `surface_container_lowest` where every second row uses a 2% tint of `primary_container` to create an "Architectural Stripe" for tracking long rows of numbers.
*   **The "Value Glow" Chart:** Data visualizations should use `secondary` for positive growth and `primary` for baselines, using a soft glow (blur) behind the data points to imply energy and movement.

---

## 6. Do’s and Don’ts

### Do
*   **Do** use asymmetrical layouts. Place a large `display-sm` balance on the left and a dense `body-sm` activity log on the right.
*   **Do** use "Negative Space" as a functional tool. Treat it as a luxury material—the more space around a number, the more important that number is.
*   **Do** use `secondary` (Orange) sparingly as a "Call to Attention," not just a brand color.

### Don’t
*   **Don’t** use black (#000000). Always use `primary` (#000613) for dark text to maintain the navy-toned sophistication.
*   **Don’t** use standard "Drop Shadows." If an element needs to feel elevated, use tonal shifts in the background color first.
*   **Don’t** use 1px dividers between inventory items. If the content feels cluttered, increase the spacing scale rather than adding lines.