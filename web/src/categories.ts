/** Colour, icon and display name per store category. Used by the map, the start panel and the trip list. */
export interface CategoryLook { color: string; tint: string; icon: string; label: string }

const LOOKS: Record<string, CategoryLook> = {
  electronics: { color: '#0891b2', tint: '#cffafe', icon: '🎧', label: 'Electronics' },
  food: { color: '#ea580c', tint: '#ffedd5', icon: '🍴', label: 'Food' },
  clothing: { color: '#7c3aed', tint: '#ede9fe', icon: '👕', label: 'Clothing' },
  toys: { color: '#ca8a04', tint: '#fef9c3', icon: '🧸', label: 'Toys' },
  beauty: { color: '#db2777', tint: '#fce7f3', icon: '💄', label: 'Beauty' },
}

/** Anything not listed falls back to grey with the name capitalised. */
export function categoryLook(category: string): CategoryLook {
  return LOOKS[category] ?? {
    color: '#57606a', tint: '#eaeef2', icon: '🏬', label: category.charAt(0).toUpperCase() + category.slice(1),
  }
}
