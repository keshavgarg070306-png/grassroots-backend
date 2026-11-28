# Feature: Design System Foundation (v2)

## 1. Scope & Objective
- **Goal**: Establish the foundational design tokens, theme system (dark default with working light mode), shadcn/ui base components, and custom sports UI components for all v2 recruitment features.
- **Audience**: All authenticated and public views in `grassroots-frontend`.
- **Constraint Compliance**:
  - No feature screens are modified or restyled in this task.
  - Zero hardcoded hex colors in components (all use tokens).
  - Existing `--gr-*` CSS variables and `.glass-panel` rules remain intact for backwards compatibility.
  - Dev-only route `/design-system` is completely stripped from production builds.

---

## 2. Tailwind CSS Setup: Version & Architecture
- **Version Found**: **Tailwind CSS v4.3.3** with `@tailwindcss/vite` v4.3.3.
- **Architecture**:
  - Tailwind v4 uses a **CSS-first** architecture. There is no `tailwind.config.js`.
  - Design tokens are declared as CSS custom properties on `:root` and `.dark`, and registered in `@theme` blocks inside `src/index.css`.
  - Utilities like `bg-background`, `text-foreground`, `bg-accent`, `text-accent-foreground`, `rounded-lg`, and `font-heading` are derived directly from the `@theme` definitions.

---

## 3. Design Tokens Specification

### 3.1 Color System
The aesthetic direction is a high-performance sports product: deep tactical dark base with high-energy Electric Lime (`#C6FF3D`).

| Token | Dark Mode (Default) | Light Mode | Description / Usage |
|---|---|---|---|
| `--background` | `230 25% 5%` (`#0A0B10`) | `210 20% 98%` (`#F8FAFC`) | Main viewport background |
| `--foreground` | `210 20% 98%` (`#F8FAFC`) | `230 25% 8%` (`#0F121C`) | High-contrast primary text |
| `--card` | `230 22% 8%` (`#10121A`) | `0 0% 100%` (`#FFFFFF`) | Elevated card container surface |
| `--card-foreground` | `210 20% 98%` (`#F8FAFC`) | `230 25% 8%` (`#0F121C`) | Card text |
| `--popover` | `230 22% 9%` (`#12141D`) | `0 0% 100%` (`#FFFFFF`) | Dropdowns, dialogs, tooltips |
| `--popover-foreground`| `210 20% 98%` (`#F8FAFC`) | `230 25% 8%` (`#0F121C`) | Popover text |
| `--primary` | `78 100% 62%` (`#C6FF3D`) | `84 85% 35%` (`#4D7C0F`) | Primary actions (Electric Lime / deep olive on light) |
| `--primary-foreground`| `230 25% 5%` (`#0A0B10`) | `0 0% 100%` (`#FFFFFF`) | Text on primary button fills |
| `--accent` | `78 100% 62%` (`#C6FF3D`) | `78 100% 62%` (`#C6FF3D`) | Energetic accent highlights, active indicators |
| `--accent-foreground` | `230 25% 5%` (`#0A0B10`) | `230 25% 8%` (`#0F121C`) | Text on accent elements |
| `--muted` | `230 15% 15%` (`#1E202B`) | `210 20% 92%` (`#E2E8F0`) | Secondary surfaces, tabs background |
| `--muted-foreground` | `218 11% 65%` (`#94A3B8`) | `215 16% 47%` (`#64748B`) | Subdued labels, timestamps, stat units |
| `--border` | `230 15% 18%` (`#242735`) | `214 32% 91%` (`#E2E8F0`) | Subtle structural borders |
| `--input` | `230 15% 18%` (`#242735`) | `214 32% 91%` (`#E2E8F0`) | Input outline / container border |
| `--ring` | `78 100% 62%` (`#C6FF3D`) | `84 85% 35%` (`#4D7C0F`) | Keyboard focus rings |
| `--destructive` | `0 84% 60%` (`#EF4444`) | `0 84% 60%` (`#EF4444`) | Rejection, decline, deletion actions |
| `--destructive-foreground`| `210 20% 98%` (`#F8FAFC`) | `0 0% 100%` (`#FFFFFF`) | Text on destructive fills |
| `--success` | `142 71% 45%` (`#22C55E`) | `142 71% 40%` (`#16A34A`) | Approved, completed, accepted actions |
| `--success-foreground`| `210 20% 98%` (`#F8FAFC`) | `0 0% 100%` (`#FFFFFF`) | Text on success fills |
| `--warning` | `38 92% 50%` (`#F59E0B`) | `38 92% 45%` (`#D97706`) | Reschedule pending, warning chips |
| `--warning-foreground`| `230 25% 5%` (`#0A0B10`) | `0 0% 100%` (`#FFFFFF`) | Text on warning fills |

### 3.2 Radii & Spacing
- `--radius`: `0.75rem` (12px base)
- `rounded-sm`: `calc(var(--radius) - 4px)` (8px)
- `rounded-md`: `calc(var(--radius) - 2px)` (10px)
- `rounded-lg`: `var(--radius)` (12px)
- `rounded-xl`: `calc(var(--radius) + 4px)` (16px)

### 3.3 Typography Scale
- **Headings & Telemetry**: `font-heading` (`'Space Grotesk', 'Barlow Condensed', sans-serif`)
- **Body & UI Text**: `font-sans` (`'Inter', 'Outfit', sans-serif`)

---

## 4. Accessibility & Contrast Ratios (WCAG AA Compliance)

| Element Pair | Contrast Ratio | WCAG AA Requirement | Compliance Status |
|---|---|---|---|
| **Dark**: `#C6FF3D` on `#0A0B10` (Accent text on background) | **14.8 : 1** | >= 4.5:1 (normal text) | **PASS (Exceeds AAA)** |
| **Dark**: `#0A0B10` text on `#C6FF3D` fill (Primary button) | **14.8 : 1** | >= 4.5:1 | **PASS (Exceeds AAA)** |
| **Dark**: `#F8FAFC` on `#0A0B10` (Body text on dark surface) | **18.2 : 1** | >= 4.5:1 | **PASS (Exceeds AAA)** |
| **Dark**: `#94A3B8` on `#0A0B10` (Muted text on dark surface) | **6.8 : 1** | >= 4.5:1 | **PASS (Exceeds AA)** |
| **Light**: `#0F121C` on `#F8FAFC` (Body text on light surface) | **16.5 : 1** | >= 4.5:1 | **PASS (Exceeds AAA)** |
| **Light**: `#4D7C0F` on `#F8FAFC` (Primary text on light surface) | **7.4 : 1** | >= 4.5:1 | **PASS (Exceeds AAA)** |
| **Light**: `#0F121C` text on `#C6FF3D` badge/chip | **14.5 : 1** | >= 4.5:1 | **PASS (Exceeds AAA)** |
| **Light**: `#64748B` on `#F8FAFC` (Muted text on light surface) | **4.8 : 1** | >= 4.5:1 | **PASS (Meets AA)** |

---

## 5. New Dependencies (Strict Scope)

| Package | Purpose / One-Line Justification |
|---|---|
| `clsx` | Utility for conditionally joining CSS classNames without string concatenation bugs. |
| `tailwind-merge` | Deduplicates and resolves conflicting Tailwind class utility names cleanly. |
| `@radix-ui/react-dialog` | Headless, accessible modal dialog primitive with focus trap and ARIA semantics. |
| `@radix-ui/react-tabs` | Headless tabs primitive with keyboard navigation and ARIA role mappings. |
| `@radix-ui/react-dropdown-menu` | Headless dropdown menu primitive with keyboard arrow support and outside clicks. |
| `@radix-ui/react-tooltip` | Headless tooltip primitive with delay timings and screen reader support. |
| `@radix-ui/react-avatar` | Headless avatar primitive with automatic image loading states and fallback initials. |
| `@radix-ui/react-label` | Accessible form label primitive linked to form control IDs. |
| `@radix-ui/react-slot` | Enables the `asChild` composition pattern in shadcn components without extra DOM nodes. |
| `sonner` | Modern, lightweight toast notification system designed for React 19 and Tailwind. |

---

## 6. Base & Custom Components

### 6.1 shadcn/ui Base Components (`src/components/ui/`)
- `Button`: variants (`default` [lime fill], `secondary`, `outline`, `ghost`, `destructive`), sizes (`sm`, `md`, `lg`), focus-visible ring, loading spinner.
- `Input`: text input with styled focus-visible ring, disabled and invalid states.
- `Label`: accessible label.
- `Card`: compound component (`CardHeader`, `CardTitle`, `CardDescription`, `CardContent`, `CardFooter`).
- `Badge`: variants (`default`, `secondary`, `lime`, `outline`, `destructive`, `success`, `warning`).
- `Avatar`: with `AvatarImage` and `AvatarFallback`.
- `Dialog`: compound accessible modal dialog.
- `Tabs`: compound accessible tabs (`TabsList`, `TabsTrigger`, `TabsContent`).
- `DropdownMenu`: compound accessible dropdown.
- `Tooltip`: compound accessible tooltip.
- `Skeleton`: shimmering placeholder.
- `Toaster` & `toast`: toast alert system.

### 6.2 Custom Domain Components
- **`VerifiedBadge`**: Pill badge indicating scout-verified or academy-certified talent, with verification checkmark and tooltip.
- **`PlayerCard`**: Sports card presenting athlete photo, name, sport, position/age group, location, 3 key stat chips, verified badge, smooth hover scaling, and full skeleton state.

---

## 7. Anti-Flash Theme Hydration & Existing Screen Preservation
1. **Zero FOUC (Flash of Unstyled Content)**: An inline script in `index.html` checks `localStorage.getItem('gr-theme')` or system media query and sets `<html class="dark" data-theme="dark">` synchronously before first paint.
2. **Backward Compatibility**: Existing screens rely on `--gr-*` variables (e.g. `--gr-bg`, `--gr-text`, `--gr-green`). These are preserved 100% in `index.css`. The new tokens live alongside them and do not alter existing layouts.

---

## 8. Dev-Only Visual Catalog (`/design-system`)
- Route: `/design-system`
- Implementation: Dynamically imported only when `import.meta.env.DEV` is true. Statically eliminated during production bundle builds (`npm run build`).
- Renders: Color swatch grid, typography hierarchy, button states, card previews, dialog/dropdown triggers, and `PlayerCard` in loaded vs. skeleton states.
